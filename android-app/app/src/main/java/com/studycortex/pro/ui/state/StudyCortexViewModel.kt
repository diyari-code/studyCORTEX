package com.studycortex.pro.ui.state

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.studycortex.pro.BuildConfig
import com.studycortex.pro.StudyCortexApplication
import com.studycortex.pro.data.backup.RestorePointInfo
import com.studycortex.pro.data.preferences.ReminderPreferences
import com.studycortex.pro.data.update.AppUpdateManager
import com.studycortex.pro.data.update.InstallerEvent
import com.studycortex.pro.data.update.ReleaseCheckOutcome
import com.studycortex.pro.data.update.ReleaseInfo
import com.studycortex.pro.data.update.UpdateUiState
import com.studycortex.pro.worker.DailyReminderWorker
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.MockTestEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.engine.ReportAnalyticsEngine
import com.studycortex.pro.domain.engine.SmartPlanEngine
import com.studycortex.pro.domain.model.ActiveMockSessionState
import com.studycortex.pro.domain.model.ActiveStudySessionState
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.DoubtItem
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.GoalItem
import com.studycortex.pro.domain.model.MistakeEntry
import com.studycortex.pro.domain.model.MockQuestion
import com.studycortex.pro.domain.model.MockQuestionResponse
import com.studycortex.pro.domain.model.MockRunModes
import com.studycortex.pro.domain.model.MockTest
import com.studycortex.pro.domain.model.MockTestAttempt
import com.studycortex.pro.domain.model.PlannedSession
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.domain.model.TestRecord
import com.studycortex.pro.service.StudyTimerForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.time.LocalDate
import java.time.YearMonth

enum class MainTab { HOME, STUDY, PROGRESS, REVISION, HUB }

enum class StudySubTab { LOGS, BACKLOG }

enum class RevSubTab { DUE, UPCOMING }

enum class HubSubTab { PROBLEMS, MOCK_TESTS, TESTS, MISTAKES, DOUBTS, CALENDAR, REPORTS }

enum class SessionSheetMode { DEFAULT, PLAN, COMPLETE, EDIT }

data class SessionSheetState(
    val mode: SessionSheetMode,
    val editingSession: StudySession? = null,
    val editingPlan: PlannedSession? = null,
    val prefillSubject: String = "",
    val prefillTopic: String = "",
    val prefillChapter: String = "General",
    val prefillCategory: String = "",
    val prefillPlannedDuration: Int = 45,
    val prefillActualDuration: Int = 45,
    val prefillType: String = "New learning",
    val targetDate: String = "",
    val elapsedSecondsSnapshot: Long = 0L,
    val matchesActiveSession: Boolean = false
)

data class ProblemSheetState(
    val editing: ProblemLog? = null,
    val prefillSubject: String = "",
    val prefillTopic: String = ""
)

data class ExamSheetState(
    val editing: ExamItem? = null
)

data class TestSheetState(
    val editing: TestRecord? = null,
    val convertFromExam: ExamItem? = null
)

data class MistakeSheetState(
    val editing: MistakeEntry? = null,
    val prefillSubject: String = "",
    val prefillTopic: String = "",
    val prefillProblem: String = ""
)

data class DoubtSheetState(
    val editing: DoubtItem? = null,
    val prefillSubject: String = "",
    val prefillTopic: String = ""
)

data class GoalSheetState(
    val editing: GoalItem? = null
)

data class MockStartSheetState(
    val mockTest: MockTest,
    val initialMode: String = MockRunModes.EXAM
)

data class AlertState(
    val title: String,
    val message: String,
    val secondaryLabel: String? = null,
    val onSecondary: (() -> Unit)? = null
)

data class ConfirmState(
    val title: String,
    val message: String,
    val confirmLabel: String = "Yes",
    val isDestructive: Boolean = false,
    val onConfirm: () -> Unit
)

data class VaultUiMeta(
    val lastCheckpointMs: Long = 0L,
    val lastExternalBackupMs: Long = 0L,
    val safFolderUri: String? = null
)

class StudyCortexViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as StudyCortexApplication
    private val repository = app.repository
    private val prefs = app.preferences

    private val _realToday = MutableStateFlow(LocalDate.now())
    val realToday: StateFlow<LocalDate> = _realToday.asStateFlow()

    private val _selectedDate = MutableStateFlow(NormalizationEngine.formatLocalDate(_realToday.value))
    val selectedDate: StateFlow<String> = _selectedDate.asStateFlow()

    private val _currentTab = MutableStateFlow(MainTab.HOME)
    val currentTab: StateFlow<MainTab> = _currentTab.asStateFlow()

    private val _studySubTab = MutableStateFlow(StudySubTab.LOGS)
    val studySubTab: StateFlow<StudySubTab> = _studySubTab.asStateFlow()

    private val _progressCategory = MutableStateFlow("SCHOOL")
    val progressCategory: StateFlow<String> = _progressCategory.asStateFlow()

    private val _revSubTab = MutableStateFlow(RevSubTab.DUE)
    val revSubTab: StateFlow<RevSubTab> = _revSubTab.asStateFlow()

    private val _hubSubTab = MutableStateFlow(HubSubTab.PROBLEMS)
    val hubSubTab: StateFlow<HubSubTab> = _hubSubTab.asStateFlow()

    private val _calYearMonth = MutableStateFlow(YearMonth.now())
    val calYearMonth: StateFlow<YearMonth> = _calYearMonth.asStateFlow()

    // Sheets & overlays
    private val _sessionSheet = MutableStateFlow<SessionSheetState?>(null)
    val sessionSheet: StateFlow<SessionSheetState?> = _sessionSheet.asStateFlow()

    private val _revEvalTarget = MutableStateFlow<RevisionItem?>(null)
    val revEvalTarget: StateFlow<RevisionItem?> = _revEvalTarget.asStateFlow()

    private val _problemSheet = MutableStateFlow<ProblemSheetState?>(null)
    val problemSheet: StateFlow<ProblemSheetState?> = _problemSheet.asStateFlow()

    private val _examSheet = MutableStateFlow<ExamSheetState?>(null)
    val examSheet: StateFlow<ExamSheetState?> = _examSheet.asStateFlow()

    private val _testSheet = MutableStateFlow<TestSheetState?>(null)
    val testSheet: StateFlow<TestSheetState?> = _testSheet.asStateFlow()

    private val _mistakeSheet = MutableStateFlow<MistakeSheetState?>(null)
    val mistakeSheet: StateFlow<MistakeSheetState?> = _mistakeSheet.asStateFlow()

    private val _doubtSheet = MutableStateFlow<DoubtSheetState?>(null)
    val doubtSheet: StateFlow<DoubtSheetState?> = _doubtSheet.asStateFlow()

    private val _goalSheet = MutableStateFlow<GoalSheetState?>(null)
    val goalSheet: StateFlow<GoalSheetState?> = _goalSheet.asStateFlow()

    // Mock Test Engine states
    private val _mockHistorySubTab = MutableStateFlow(false)
    val mockHistorySubTab: StateFlow<Boolean> = _mockHistorySubTab.asStateFlow()

    private val _showImportMockSheet = MutableStateFlow(false)
    val showImportMockSheet: StateFlow<Boolean> = _showImportMockSheet.asStateFlow()

    private val _mockStartSheet = MutableStateFlow<MockStartSheetState?>(null)
    val mockStartSheet: StateFlow<MockStartSheetState?> = _mockStartSheet.asStateFlow()

    private val _activeMockSession = MutableStateFlow<ActiveMockSessionState?>(null)
    val activeMockSession: StateFlow<ActiveMockSessionState?> = _activeMockSession.asStateFlow()

    private val _isMockRunnerOpen = MutableStateFlow(false)
    val isMockRunnerOpen: StateFlow<Boolean> = _isMockRunnerOpen.asStateFlow()

    private val _liveMockElapsedSeconds = MutableStateFlow(0L)
    val liveMockElapsedSeconds: StateFlow<Long> = _liveMockElapsedSeconds.asStateFlow()

    private val _practiceMistakeSavedQIds = MutableStateFlow<Set<String>>(emptySet())
    val practiceMistakeSavedQIds: StateFlow<Set<String>> = _practiceMistakeSavedQIds.asStateFlow()

    private val _viewingMockAttemptTarget = MutableStateFlow<MockTestAttempt?>(null)
    private val mockPersistMutex = Mutex()
    private val mockSubmitMutex = Mutex()

    private val _showSettingsSheet = MutableStateFlow(false)
    val showSettingsSheet: StateFlow<Boolean> = _showSettingsSheet.asStateFlow()

    private val _showSearchOverlay = MutableStateFlow(false)
    val showSearchOverlay: StateFlow<Boolean> = _showSearchOverlay.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _alertState = MutableStateFlow<AlertState?>(null)
    val alertState: StateFlow<AlertState?> = _alertState.asStateFlow()

    private val _confirmState = MutableStateFlow<ConfirmState?>(null)
    val confirmState: StateFlow<ConfirmState?> = _confirmState.asStateFlow()

    private val _isAppForeground = MutableStateFlow(true)

    private val _updateUiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateUiState: StateFlow<UpdateUiState> = _updateUiState.asStateFlow()
    private val _dismissedBannerTag = MutableStateFlow("")
    val dismissedBannerTag: StateFlow<String> = _dismissedBannerTag.asStateFlow()
    private var updateDownloadJob: Job? = null
    private var pendingAutoInstallAfterPermission = false

    val autoCheckUpdates: StateFlow<Boolean> = prefs.autoCheckUpdatesFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        true
    )

    val skippedUpdateTag: StateFlow<String> = prefs.skippedUpdateTagFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ""
    )

    val appState: StateFlow<AppStateSnapshot> = repository.stateFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppStateSnapshot()
    )

    val viewingMockAttempt: StateFlow<MockTestAttempt?> = combine(
        appState,
        _viewingMockAttemptTarget
    ) { state, target ->
        if (target == null) null
        else state.mockAttempts.firstOrNull { it.id == target.id } ?: target
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeSession: StateFlow<ActiveStudySessionState?> = prefs.activeSessionFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        null
    )

    val selectedHomeExamId: StateFlow<String> = prefs.selectedHomeExamIdFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ""
    )

    val reminderPrefs: StateFlow<ReminderPreferences> = prefs.reminderPrefsFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ReminderPreferences()
    )

    val vaultMeta: StateFlow<VaultUiMeta> = combine(
        prefs.lastVaultCheckpointMsFlow,
        prefs.lastExternalBackupMsFlow,
        prefs.safBackupFolderUriFlow
    ) { cp, ext, uri ->
        VaultUiMeta(cp, ext, uri)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, VaultUiMeta())

    private val _liveElapsedSeconds = MutableStateFlow(0L)
    val liveElapsedSeconds: StateFlow<Long> = _liveElapsedSeconds.asStateFlow()

    val headerDateOptions: StateFlow<List<NormalizationEngine.HeaderDateOption>> = combine(
        appState, _selectedDate, _realToday
    ) { state, sel, today ->
        NormalizationEngine.buildOrderedHeaderDates(state, sel, today)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val homeMetrics: StateFlow<ReportAnalyticsEngine.HomeMetrics> = combine(
        appState, _selectedDate
    ) { state, sel ->
        ReportAnalyticsEngine.computeHomeMetrics(state, sel)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ReportAnalyticsEngine.HomeMetrics(0, 270, 0, null, 0.0, 0, 0, 0, 0)
    )

    val dailyPlan: StateFlow<List<SmartPlanEngine.DailyPlanItem>> = combine(
        appState, _selectedDate, _realToday
    ) { state, sel, today ->
        SmartPlanEngine.buildDailyPlan(state, sel, NormalizationEngine.formatLocalDate(today))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val examPartition: StateFlow<ExamReadinessEngine.ExamPartition> = combine(
        appState, _realToday
    ) { state, today ->
        ExamReadinessEngine.partitionExams(state.exams, today)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ExamReadinessEngine.ExamPartition(emptyList(), emptyList())
    )

    val searchResults: StateFlow<List<ReportAnalyticsEngine.SearchResultItem>> = combine(
        appState, _searchQuery
    ) { state, q ->
        ReportAnalyticsEngine.executeGlobalSearch(state, q)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hasAnyOpenOverlay: Boolean
        get() = _isMockRunnerOpen.value ||
            _viewingMockAttemptTarget.value != null ||
            _showImportMockSheet.value ||
            _mockStartSheet.value != null ||
            _showSearchOverlay.value ||
            _showSettingsSheet.value ||
            _sessionSheet.value != null ||
            _revEvalTarget.value != null ||
            _problemSheet.value != null ||
            _examSheet.value != null ||
            _testSheet.value != null ||
            _mistakeSheet.value != null ||
            _doubtSheet.value != null ||
            _goalSheet.value != null ||
            _confirmState.value != null ||
            _alertState.value != null

    init {
        viewModelScope.launch {
            repository.runMidnightRolloverAndSanitize(LocalDate.now())
            val active = prefs.getActiveSession()
            if (active != null) {
                refreshElapsedNow(active)
                StudyTimerForegroundService.sync(app)
            }
            val savedMock = prefs.getActiveMockSession()
            if (savedMock != null) {
                _activeMockSession.value = savedMock
                refreshMockElapsedNow(savedMock)
            }
            AppUpdateManager.cleanupStaleApks(app)
            restoreCachedUpdateStateOffline()
            val now = System.currentTimeMillis()
            if (prefs.getAutoCheckUpdates() &&
                now - prefs.getLastUpdateCheckMs() >= AppUpdateManager.AUTO_CHECK_INTERVAL_MS
            ) {
                checkForUpdates(silent = true)
            }
        }

        // Listen for PackageInstaller.Session callbacks
        viewModelScope.launch {
            AppUpdateManager.installerEvents.collect { event ->
                handleInstallerEvent(event)
            }
        }

        // Foreground-only 1s study timer ticker — zero background CPU usage!
        viewModelScope.launch {
            combine(activeSession, _isAppForeground) { session, fg -> session to fg }
                .collectLatest { (session, fg) ->
                    if (session == null) {
                        _liveElapsedSeconds.value = 0L
                        return@collectLatest
                    }
                    refreshElapsedNow(session)
                    if (!fg || session.isPaused) return@collectLatest
                    while (_isAppForeground.value) {
                        val cur = activeSession.value ?: break
                        if (cur.isPaused) {
                            refreshElapsedNow(cur)
                            break
                        }
                        refreshElapsedNow(cur)
                        delay(1000L)
                    }
                }
        }

        // Foreground-only 1s mock test ticker with Exam auto-submit at 00:00
        viewModelScope.launch {
            combine(_activeMockSession, _isAppForeground, _isMockRunnerOpen) { mockSes, fg, runnerOpen ->
                Triple(mockSes, fg, runnerOpen)
            }.collectLatest { (mockSes, fg, runnerOpen) ->
                if (mockSes == null) {
                    _liveMockElapsedSeconds.value = 0L
                    return@collectLatest
                }
                refreshMockElapsedNow(mockSes)
                if (!fg || mockSes.isPaused) return@collectLatest
                while (_isAppForeground.value) {
                    val cur = _activeMockSession.value ?: break
                    if (cur.isPaused) {
                        refreshMockElapsedNow(cur)
                        break
                    }
                    val elapsed = refreshMockElapsedNow(cur)
                    if (runnerOpen && cur.mode == MockRunModes.EXAM && elapsed >= cur.durationSec) {
                        submitActiveMockTest(autoSubmittedByTimer = true)
                        break
                    }
                    delay(1000L)
                }
            }
        }
    }

    private fun refreshElapsedNow(session: ActiveStudySessionState) {
        _liveElapsedSeconds.value = session.computeElapsedSeconds(
            nowWallMs = System.currentTimeMillis(),
            nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
            currentBootId = StudyTimerForegroundService.currentBootId(app)
        )
    }

    private fun refreshMockElapsedNow(session: ActiveMockSessionState): Long {
        val elapsed = session.computeElapsedSeconds(
            nowWallMs = System.currentTimeMillis(),
            nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
            currentBootId = StudyTimerForegroundService.currentBootId(app)
        )
        _liveMockElapsedSeconds.value = elapsed
        return elapsed
    }

    fun setAppForeground(foreground: Boolean) {
        _isAppForeground.value = foreground
        if (foreground) {
            onResumeDateCheck()
            activeSession.value?.let { refreshElapsedNow(it) }
            _activeMockSession.value?.let { refreshMockElapsedNow(it) }
            val uState = _updateUiState.value
            if (pendingAutoInstallAfterPermission && AppUpdateManager.canInstallPackages(app)) {
                pendingAutoInstallAfterPermission = false
                if (uState is UpdateUiState.ReadyToInstall) {
                    startPackageInstallerSession(uState.release, uState.apkFile)
                }
            } else if (uState is UpdateUiState.ReadyToInstall && uState.needsInstallPermission) {
                if (AppUpdateManager.canInstallPackages(app)) {
                    _updateUiState.value = uState.copy(needsInstallPermission = false)
                }
            }
            viewModelScope.launch {
                val now = System.currentTimeMillis()
                if (prefs.getAutoCheckUpdates() &&
                    now - prefs.getLastUpdateCheckMs() >= AppUpdateManager.AUTO_CHECK_INTERVAL_MS
                ) {
                    checkForUpdates(silent = true)
                }
            }
        }
    }

    fun onResumeDateCheck() {
        val now = LocalDate.now()
        val prevToday = _realToday.value
        if (now != prevToday) {
            val wasViewingToday = _selectedDate.value == NormalizationEngine.formatLocalDate(prevToday)
            _realToday.value = now
            if (wasViewingToday) {
                _selectedDate.value = NormalizationEngine.formatLocalDate(now)
            }
            viewModelScope.launch {
                repository.runMidnightRolloverAndSanitize(now)
            }
        }
    }

    // Navigation
    fun selectTab(tab: MainTab) { _currentTab.value = tab }
    fun selectStudySubTab(tab: StudySubTab) { _studySubTab.value = tab }
    fun selectProgressCategory(category: String) { _progressCategory.value = category.uppercase() }
    fun selectRevSubTab(tab: RevSubTab) { _revSubTab.value = tab }
    fun selectHubSubTab(tab: HubSubTab) { _hubSubTab.value = tab }
    fun selectDate(isoDate: String) {
        val norm = NormalizationEngine.normalizeDateStr(isoDate)
        if (norm.isNotEmpty()) _selectedDate.value = norm
    }
    fun shiftCalendarMonth(delta: Long) { _calYearMonth.value = _calYearMonth.value.plusMonths(delta) }
    fun jumpCalendarToday() { _calYearMonth.value = YearMonth.now() }

    fun handleBackPress(): Boolean {
        return when {
            _alertState.value != null -> { _alertState.value = null; true }
            _confirmState.value != null -> { _confirmState.value = null; true }
            _isMockRunnerOpen.value -> { minimizeActiveMockRunner(); true }
            _viewingMockAttemptTarget.value != null -> { _viewingMockAttemptTarget.value = null; true }
            _showImportMockSheet.value -> { _showImportMockSheet.value = false; true }
            _mockStartSheet.value != null -> { _mockStartSheet.value = null; true }
            _showSearchOverlay.value -> { _showSearchOverlay.value = false; _searchQuery.value = ""; true }
            _showSettingsSheet.value -> { _showSettingsSheet.value = false; true }
            _sessionSheet.value != null -> { _sessionSheet.value = null; true }
            _revEvalTarget.value != null -> { _revEvalTarget.value = null; true }
            _problemSheet.value != null -> { _problemSheet.value = null; true }
            _examSheet.value != null -> { _examSheet.value = null; true }
            _testSheet.value != null -> { _testSheet.value = null; true }
            _mistakeSheet.value != null -> { _mistakeSheet.value = null; true }
            _doubtSheet.value != null -> { _doubtSheet.value = null; true }
            _goalSheet.value != null -> { _goalSheet.value = null; true }
            _currentTab.value != MainTab.HOME -> { _currentTab.value = MainTab.HOME; true }
            else -> false
        }
    }

    // Overlays
    fun openSearch() { _showSearchOverlay.value = true }
    fun closeSearch() { _showSearchOverlay.value = false; _searchQuery.value = "" }
    fun updateSearchQuery(q: String) { _searchQuery.value = q }
    fun openSettings() {
        _showSettingsSheet.value = true
        viewModelScope.launch {
            val st = _updateUiState.value
            val now = System.currentTimeMillis()
            if ((st is UpdateUiState.Idle || st is UpdateUiState.UpToDate) &&
                now - prefs.getLastUpdateCheckMs() >= AppUpdateManager.SETTINGS_OPEN_CHECK_INTERVAL_MS
            ) {
                checkForUpdates(silent = true)
            }
        }
    }
    fun closeSettings() { _showSettingsSheet.value = false }
    fun dismissAlert() { _alertState.value = null }
    fun dismissConfirm() { _confirmState.value = null }

    fun showAlert(
        title: String,
        message: String,
        secondaryLabel: String? = null,
        onSecondary: (() -> Unit)? = null
    ) {
        _alertState.value = AlertState(title, message, secondaryLabel, onSecondary)
    }

    fun showConfirm(
        title: String,
        message: String,
        confirmLabel: String = "Yes",
        isDestructive: Boolean = false,
        onConfirm: () -> Unit
    ) {
        _confirmState.value = ConfirmState(title, message, confirmLabel, isDestructive, onConfirm)
    }

    fun openNewSessionSheet(mode: SessionSheetMode = SessionSheetMode.DEFAULT) {
        _sessionSheet.value = SessionSheetState(mode = mode)
    }

    fun openEditSessionSheet(session: StudySession) {
        _sessionSheet.value = SessionSheetState(
            mode = SessionSheetMode.EDIT,
            editingSession = session,
            prefillSubject = session.subject,
            prefillTopic = session.topic,
            prefillChapter = session.chapter,
            prefillCategory = session.category,
            prefillPlannedDuration = session.plannedMin,
            prefillActualDuration = session.actualMin,
            prefillType = NormalizationEngine.canonicalizeSessionType(session.type)
        )
    }

    fun openEditPlanSheet(plan: PlannedSession) {
        _sessionSheet.value = SessionSheetState(
            mode = SessionSheetMode.PLAN,
            editingPlan = plan,
            prefillSubject = plan.subject,
            prefillTopic = plan.topic,
            prefillChapter = plan.chapter,
            prefillCategory = plan.category,
            prefillPlannedDuration = plan.dur,
            prefillActualDuration = plan.dur,
            prefillType = NormalizationEngine.canonicalizeSessionType(plan.type)
        )
    }

    fun openCompleteTimerSheet() {
        viewModelScope.launch {
            val active = activeSession.value ?: prefs.getActiveSession() ?: return@launch
            val elapsedSec = active.computeElapsedSeconds(
                nowWallMs = System.currentTimeMillis(),
                nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                currentBootId = StudyTimerForegroundService.currentBootId(app)
            )
            _liveElapsedSeconds.value = elapsedSec
            val elapsedMin = ((elapsedSec + 30L) / 60L).toInt().coerceIn(1, 1440)
            val plannedMin = active.plannedMin.coerceIn(1, 1440)
            _sessionSheet.value = SessionSheetState(
                mode = SessionSheetMode.COMPLETE,
                prefillSubject = active.subj,
                prefillTopic = active.topic,
                prefillChapter = active.chapter,
                prefillCategory = active.category,
                prefillPlannedDuration = plannedMin,
                prefillActualDuration = elapsedMin,
                prefillType = NormalizationEngine.canonicalizeSessionType(active.type),
                targetDate = NormalizationEngine.formatLocalDate(LocalDate.now()),
                elapsedSecondsSnapshot = elapsedSec,
                matchesActiveSession = true
            )
        }
    }

    fun closeSessionSheet() { _sessionSheet.value = null }

    fun openRevEval(item: RevisionItem) { _revEvalTarget.value = item }
    fun closeRevEval() { _revEvalTarget.value = null }

    fun openProblemSheet(editing: ProblemLog? = null, prefillSubj: String = "", prefillTopic: String = "") {
        _problemSheet.value = ProblemSheetState(editing, prefillSubj, prefillTopic)
    }
    fun closeProblemSheet() { _problemSheet.value = null }

    fun openExamSheet(editing: ExamItem? = null) { _examSheet.value = ExamSheetState(editing) }
    fun closeExamSheet() { _examSheet.value = null }

    fun openTestSheet(editing: TestRecord? = null, convertFromExam: ExamItem? = null) {
        _testSheet.value = TestSheetState(editing, convertFromExam)
    }
    fun closeTestSheet() { _testSheet.value = null }

    fun openMistakeSheet(
        editing: MistakeEntry? = null,
        prefillSubj: String = "",
        prefillTopic: String = "",
        prefillProblem: String = ""
    ) {
        _mistakeSheet.value = MistakeSheetState(editing, prefillSubj, prefillTopic, prefillProblem)
    }
    fun closeMistakeSheet() { _mistakeSheet.value = null }

    fun openDoubtSheet(editing: DoubtItem? = null, prefillSubj: String = "", prefillTopic: String = "") {
        _doubtSheet.value = DoubtSheetState(editing, prefillSubj, prefillTopic)
    }
    fun closeDoubtSheet() { _doubtSheet.value = null }

    fun openGoalSheet(editing: GoalItem? = null) { _goalSheet.value = GoalSheetState(editing) }
    fun closeGoalSheet() { _goalSheet.value = null }

    fun navigateFromSearch(item: ReportAnalyticsEngine.SearchResultItem) {
        closeSearch()
        when (item.category) {
            ReportAnalyticsEngine.SearchCategory.TOPIC -> {
                item.syllabusCategory?.let { _progressCategory.value = it }
                _currentTab.value = MainTab.PROGRESS
            }
            ReportAnalyticsEngine.SearchCategory.SESSION -> {
                item.targetDate?.let { selectDate(it) }
                _studySubTab.value = StudySubTab.LOGS
                _currentTab.value = MainTab.STUDY
            }
            ReportAnalyticsEngine.SearchCategory.REVISION -> {
                _revSubTab.value = RevSubTab.DUE
                _currentTab.value = MainTab.REVISION
            }
            ReportAnalyticsEngine.SearchCategory.PROBLEM -> {
                _hubSubTab.value = HubSubTab.PROBLEMS
                _currentTab.value = MainTab.HUB
            }
            ReportAnalyticsEngine.SearchCategory.TEST,
            ReportAnalyticsEngine.SearchCategory.EXAM -> {
                _hubSubTab.value = HubSubTab.TESTS
                _currentTab.value = MainTab.HUB
            }
            ReportAnalyticsEngine.SearchCategory.MOCK_TEST -> {
                _mockHistorySubTab.value = false
                _hubSubTab.value = HubSubTab.MOCK_TESTS
                _currentTab.value = MainTab.HUB
            }
            ReportAnalyticsEngine.SearchCategory.MISTAKE -> {
                _hubSubTab.value = HubSubTab.MISTAKES
                _currentTab.value = MainTab.HUB
            }
            ReportAnalyticsEngine.SearchCategory.DOUBT -> {
                _hubSubTab.value = HubSubTab.DOUBTS
                _currentTab.value = MainTab.HUB
            }
            ReportAnalyticsEngine.SearchCategory.GOAL -> {
                _currentTab.value = MainTab.PROGRESS
            }
        }
    }

    // Exam switcher
    fun selectHomeExam(id: String) {
        viewModelScope.launch { prefs.setSelectedHomeExamId(id) }
    }

    // Timer actions
    fun startStudyTimer(item: SmartPlanEngine.DailyPlanItem) {
        val current = activeSession.value
        if (current != null && current.matchesTask(item.subj, item.topic, item.planId, item.backlogId)) {
            if (current.isPaused) {
                togglePauseTimer()
            }
            _currentTab.value = MainTab.HOME
            return
        }
        val begin = {
            viewModelScope.launch {
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                val resolvedCategory = item.category.ifBlank {
                    NormalizationEngine.inferSubjectCategory(item.subj, appState.value)
                }.uppercase()
                val session = ActiveStudySessionState(
                    subj = item.subj,
                    topic = item.topic,
                    chapter = item.chapter.ifBlank { "General" },
                    category = resolvedCategory,
                    plannedMin = item.dur.coerceIn(1, 1440),
                    type = NormalizationEngine.canonicalizeSessionType(item.type),
                    planId = item.planId,
                    backlogId = item.backlogId,
                    startWallMs = nowWall,
                    lastResumeWallMs = nowWall,
                    lastResumeElapsedRealtimeMs = nowElapsed,
                    bootId = StudyTimerForegroundService.currentBootId(app),
                    accumulatedSeconds = 0L,
                    isPaused = false
                )
                prefs.setActiveSession(session)
                _liveElapsedSeconds.value = 0L
                StudyTimerForegroundService.sync(app)
                _currentTab.value = MainTab.HOME
            }
        }
        if (current != null) {
            showConfirm(
                title = "Switch Active Timer?",
                message = "A session timer is already running for \"${current.subj} — ${current.topic}\". Stop it and start \"${item.subj} — ${item.topic}\" instead?",
                confirmLabel = "Switch Timer"
            ) { begin() }
        } else {
            begin()
        }
    }

    fun togglePauseTimer() {
        viewModelScope.launch {
            val active = activeSession.value ?: return@launch
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            val bootId = StudyTimerForegroundService.currentBootId(app)
            val updated = if (active.isPaused) {
                active.copy(
                    isPaused = false,
                    lastResumeWallMs = nowWall,
                    lastResumeElapsedRealtimeMs = nowElapsed,
                    bootId = bootId
                )
            } else {
                val elapsed = active.computeElapsedSeconds(nowWall, nowElapsed, bootId)
                active.copy(isPaused = true, accumulatedSeconds = elapsed)
            }
            prefs.setActiveSession(updated)
            refreshElapsedNow(updated)
            StudyTimerForegroundService.sync(app)
        }
    }

    fun cancelTimerWithConfirm() {
        val active = activeSession.value ?: return
        showConfirm(
            title = "Cancel Active Session?",
            message = "Discard the running timer for \"${active.subj} — ${active.topic}\"?",
            confirmLabel = "Discard",
            isDestructive = true
        ) {
            viewModelScope.launch {
                prefs.setActiveSession(null)
                _liveElapsedSeconds.value = 0L
                StudyTimerForegroundService.stop(app)
            }
        }
    }

    // Repository CRUD wrappers
    fun saveSession(
        session: StudySession,
        autoScheduleR1: Boolean,
        matchesActive: Boolean
    ) {
        viewModelScope.launch {
            repository.saveOrUpdateSession(session, autoScheduleR1, matchesActive, activeSession.value)
            if (matchesActive) {
                StudyTimerForegroundService.stop(app)
            }
            _sessionSheet.value = null
        }
    }

    fun savePlannedSession(plan: PlannedSession) {
        viewModelScope.launch {
            val updatedTimer = repository.savePlannedSession(plan)
            if (updatedTimer) {
                StudyTimerForegroundService.sync(app)
            }
            _sessionSheet.value = null
        }
    }

    fun deletePlannedSession(plan: PlannedSession) {
        deletePlannedSessionById(plan.id, "${plan.subject} — ${plan.topic}")
    }

    fun deletePlannedSessionById(planId: String, label: String) {
        showConfirm(
            title = "Delete Planned Task?",
            message = "Delete \"$label\" from your plan?",
            confirmLabel = "Delete",
            isDestructive = true
        ) {
            viewModelScope.launch {
                val stoppedActive = repository.deletePlannedSession(planId)
                if (stoppedActive) {
                    _liveElapsedSeconds.value = 0L
                    StudyTimerForegroundService.stop(app)
                }
            }
        }
    }

    fun deleteSession(session: StudySession) {
        showConfirm(
            title = "Delete Study Session?",
            message = "Delete \"${session.subject} — ${session.topic}\" (${session.actualMin}m)? Topic mastery and orphaned R1 revisions will be recalculated.",
            confirmLabel = "Delete",
            isDestructive = true
        ) {
            viewModelScope.launch { repository.deleteSession(session.id) }
        }
    }

    fun generateSmartPlan() {
        viewModelScope.launch {
            val sel = _selectedDate.value
            val currentItems = dailyPlan.value
            val hasPending = currentItems.any { !it.completed }
            if (hasPending) {
                showAlert("Plan Active", "Complete or skip your pending items in the Smart Daily Plan before generating new exam-focus tasks.")
                return@launch
            }
            val added = repository.generateManualPlanAdditions(sel, _realToday.value)
            if (added > 0) {
                showAlert("Smart Plan Updated", "Added $added exam-focus task(s) to your plan for $sel.")
            } else {
                showAlert("All Caught Up", "No unstudied weak or exam-focus topics remain right now. Add exams or syllabus topics to generate more.")
            }
        }
    }

    fun skipPlanItem(item: SmartPlanEngine.DailyPlanItem) {
        val label = if (item.revId != null) "Skip revision for today?" else "Move task to Backlog?"
        val msg = if (item.revId != null) {
            "Hide \"${item.subj} — ${item.topic}\" from today's plan? It stays in your Revision Queue."
        } else {
            "Remove \"${item.subj} — ${item.topic}\" from today's plan and move it to Backlog?"
        }
        showConfirm(label, msg, confirmLabel = "Skip") {
            viewModelScope.launch {
                val active = activeSession.value
                val key = NormalizationEngine.makeTopicKey(item.subj, item.topic)
                repository.skipPlanItem(item, _selectedDate.value)
                if (active != null && NormalizationEngine.makeTopicKey(active.subj, active.topic) == key) {
                    _liveElapsedSeconds.value = 0L
                    StudyTimerForegroundService.stop(app)
                }
            }
        }
    }

    fun dismissBacklog(id: String, label: String) {
        showConfirm(
            title = "Dismiss Backlog Item?",
            message = "Remove \"$label\" from your backlog?",
            confirmLabel = "Dismiss",
            isDestructive = true
        ) {
            viewModelScope.launch {
                val stoppedActive = repository.dismissBacklogItem(id)
                if (stoppedActive) {
                    _liveElapsedSeconds.value = 0L
                    StudyTimerForegroundService.stop(app)
                }
            }
        }
    }

    fun submitRevisionEvaluation(
        item: RevisionItem,
        understanding: Int,
        recall: String,
        explain: String
    ) {
        viewModelScope.launch {
            val next = repository.completeRevisionEvaluation(
                revId = item.id,
                completedDate = _selectedDate.value,
                understanding = understanding,
                recall = recall,
                explain = explain
            )
            _revEvalTarget.value = null
            if (next != null) {
                val msg = if (next.stage == "R1") {
                    "Reset to R1 for deeper reinforcement. Next recall: ${next.scheduledDate}."
                } else {
                    "Great recall! Next stage ${next.stage} scheduled for ${next.scheduledDate}."
                }
                showAlert("Revision Completed", msg)
            } else {
                showAlert("Revision Mastered", "Completed ${item.stage} for ${item.subject} — ${item.topic}.")
            }
        }
    }

    fun deleteRevision(item: RevisionItem) {
        showConfirm(
            title = "Delete Revision?",
            message = "Delete ${item.stage} revision for \"${item.subject} — ${item.topic}\"?",
            confirmLabel = "Delete",
            isDestructive = true
        ) {
            viewModelScope.launch {
                repository.deleteRevision(item.id)
                if (_revEvalTarget.value?.id == item.id) {
                    _revEvalTarget.value = null
                }
            }
        }
    }

    fun saveProblem(problem: ProblemLog, chainMistake: Boolean) {
        viewModelScope.launch {
            repository.saveOrUpdateProblem(problem)
            _problemSheet.value = null
            if (chainMistake) {
                openMistakeSheet(
                    prefillSubj = problem.subject,
                    prefillTopic = problem.topic,
                    prefillProblem = problem.source
                )
            }
        }
    }

    fun deleteProblem(item: ProblemLog) {
        showConfirm("Delete Problem Log?", "Delete \"${item.source}\" (${item.subject} — ${item.topic})?", "Delete", isDestructive = true) {
            viewModelScope.launch { repository.deleteProblem(item.id) }
        }
    }

    fun saveExam(exam: ExamItem) {
        viewModelScope.launch {
            repository.saveOrUpdateExam(exam)
            _examSheet.value = null
        }
    }

    fun deleteExam(exam: ExamItem) {
        showConfirm("Delete Exam?", "Delete exam \"${exam.name}\" (${exam.date})?", "Delete", isDestructive = true) {
            viewModelScope.launch { repository.deleteExam(exam.id) }
        }
    }

    fun saveTest(record: TestRecord, convertFromExamId: String?, removeExam: Boolean) {
        viewModelScope.launch {
            repository.saveOrUpdateTest(record, convertFromExamId, removeExam, _realToday.value)
            _testSheet.value = null
        }
    }

    fun deleteTest(test: TestRecord) {
        showConfirm("Delete Test Record?", "Delete \"${test.name}\" (${test.subject})? Mastery & orphaned weak-topic R1 revisions will update automatically.", "Delete", isDestructive = true) {
            viewModelScope.launch { repository.deleteTest(test.id) }
        }
    }

    fun saveMistake(entry: MistakeEntry) {
        viewModelScope.launch {
            repository.saveOrUpdateMistake(entry)
            _mistakeSheet.value = null
        }
    }

    fun deleteMistake(entry: MistakeEntry) {
        showConfirm("Delete Mistake?", "Delete mistake entry for \"${entry.problem}\"?", "Delete", isDestructive = true) {
            viewModelScope.launch { repository.deleteMistake(entry.id) }
        }
    }

    fun saveDoubt(item: DoubtItem) {
        viewModelScope.launch {
            repository.saveOrUpdateDoubt(item)
            _doubtSheet.value = null
        }
    }

    fun toggleDoubtStatus(item: DoubtItem) {
        val next = if (item.status == "OPEN") "RESOLVED" else "OPEN"
        viewModelScope.launch { repository.saveOrUpdateDoubt(item.copy(status = next)) }
    }

    fun deleteDoubt(item: DoubtItem) {
        showConfirm("Delete Doubt?", "Delete doubt on \"${item.topic}\"?", "Delete", isDestructive = true) {
            viewModelScope.launch { repository.deleteDoubt(item.id) }
        }
    }

    fun saveGoal(goal: GoalItem) {
        viewModelScope.launch {
            repository.saveOrUpdateGoal(goal)
            _goalSheet.value = null
        }
    }

    fun updateGoalProgress(goal: GoalItem, newPercent: Int) {
        viewModelScope.launch {
            repository.saveOrUpdateGoal(goal.copy(current = newPercent.coerceIn(0, 100)))
        }
    }

    fun reopenGoal(goal: GoalItem) {
        viewModelScope.launch { repository.reopenGoal(goal) }
    }

    fun deleteGoal(goal: GoalItem) {
        showConfirm("Delete Goal?", "Delete goal \"${goal.target}\"?", "Delete", isDestructive = true) {
            viewModelScope.launch { repository.deleteGoal(goal.id) }
        }
    }

    fun deleteSyllabusTopic(id: String, label: String) {
        showConfirm("Delete Topic?", "Remove \"$label\" from your Syllabus tracker?", "Delete", isDestructive = true) {
            viewModelScope.launch { repository.deleteSyllabusTopic(id) }
        }
    }

    private val _restorePoints = MutableStateFlow<List<RestorePointInfo>>(emptyList())
    val restorePoints: StateFlow<List<RestorePointInfo>> = _restorePoints.asStateFlow()

    fun refreshRestorePoints() {
        viewModelScope.launch {
            _restorePoints.value = app.backupVault.listRestorePoints()
        }
    }

    fun backupNow() {
        viewModelScope.launch {
            val res = app.backupVault.writeCheckpointNow(forceRestorePoint = true, reasonTag = "manual")
            _restorePoints.value = app.backupVault.listRestorePoints()
            res.onSuccess { safSynced ->
                val extra = if (safSynced) " Also synced to your Auto-Backup Folder." else ""
                showAlert("Backup Saved", "Internal checkpoint & restore point updated.$extra")
            }.onFailure { err ->
                showAlert("Backup Error", err.message ?: "Failed to create backup snapshot.")
            }
        }
    }

    fun setSafFolderUri(uri: Uri) {
        viewModelScope.launch {
            prefs.setSafBackupFolderUri(uri.toString())
            val res = app.backupVault.writeCheckpointNow(forceRestorePoint = false, reasonTag = "saf")
            res.onSuccess { ok ->
                if (ok) showAlert("Auto-Backup Folder Connected", "StudyCORTEX will automatically write backups to this folder on every update.")
                else showAlert("Folder Saved", "Folder saved, though initial write could not complete. Check storage permission.")
            }
        }
    }

    fun clearSafFolder() {
        viewModelScope.launch {
            prefs.setSafBackupFolderUri(null)
            showAlert("Auto-Backup Folder Cleared", "Internal checkpoints & 7 rolling restore points remain active.")
        }
    }

    fun exportJsonToUri(uri: Uri) {
        viewModelScope.launch {
            app.backupVault.exportToUri(uri).onSuccess { bytes ->
                val kb = (bytes / 1024L).coerceAtLeast(1L)
                showAlert("Export Complete", "Saved StudyCORTEX JSON backup (${kb} KB). Compatible with Web App @27.")
            }.onFailure { err ->
                showAlert("Export Failed", err.message ?: "Could not save JSON backup.")
            }
        }
    }

    fun prepareShareJsonIntent(onReady: (Intent) -> Unit) {
        viewModelScope.launch {
            app.backupVault.createShareIntent().onSuccess(onReady).onFailure { err ->
                showAlert("Share Failed", err.message ?: "Could not prepare JSON share file.")
            }
        }
    }

    fun importJsonFromUri(uri: Uri, mergeWithExisting: Boolean) {
        viewModelScope.launch {
            app.backupVault.importFromUri(uri, mergeWithExisting).onSuccess { count ->
                _restorePoints.value = app.backupVault.listRestorePoints()
                val modeTxt = if (mergeWithExisting) "Smart Merged" else "Replaced All"
                showAlert("Import Successful", "$modeTxt complete! $count total records now stored safely in your Local Vault.")
            }.onFailure { err ->
                showAlert("Import Failed", "Invalid or unreadable backup JSON: ${err.message ?: "Unknown error"}")
            }
        }
    }

    fun restoreFromPoint(rp: RestorePointInfo) {
        showConfirm(
            title = "Restore Snapshot?",
            message = "Restore \"${rp.label}\" (${rp.sizeBytes / 1024L} KB)? Your current state will be saved as a pre_restore safety point first.",
            confirmLabel = "Restore"
        ) {
            viewModelScope.launch {
                app.backupVault.restoreFromPoint(rp.fileName).onSuccess { count ->
                    _restorePoints.value = app.backupVault.listRestorePoints()
                    showAlert("Restored!", "Database restored with $count records.")
                }.onFailure { err ->
                    showAlert("Restore Failed", err.message ?: "Could not restore snapshot.")
                }
            }
        }
    }

    fun updateReminders(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            prefs.setReminderPrefs(enabled, hour, minute)
            DailyReminderWorker.scheduleOrCancel(app, ReminderPreferences(enabled, hour, minute))
        }
    }

    fun saveDailyGoal(minutes: Int) {
        viewModelScope.launch {
            prefs.setDailyGoalMinutes(minutes.coerceIn(15, 1440))
            showAlert("Daily Goal Updated", "Target set to ${minutes.coerceIn(15, 1440)} minutes/day.")
        }
    }

    fun resetSystemDoubleConfirmed() {
        showConfirm(
            title = "Reset ALL Data?",
            message = "This will permanently erase all local study sessions, exams, tests, revisions, problems, mistakes, doubts, syllabus, and goals. Consider exporting a JSON backup first.",
            confirmLabel = "Continue",
            isDestructive = true
        ) {
            showConfirm(
                title = "Final Confirmation",
                message = "Are you absolutely sure? A pre_reset safety restore point will be created automatically before clearing.",
                confirmLabel = "ERASE EVERYTHING",
                isDestructive = true
            ) {
                viewModelScope.launch {
                    app.backupVault.createPreResetSafetyPoint()
                    repository.resetAllData()
                    _activeMockSession.value = null
                    _isMockRunnerOpen.value = false
                    _viewingMockAttemptTarget.value = null
                    _practiceMistakeSavedQIds.value = emptySet()
                    StudyTimerForegroundService.stop(app)
                    _restorePoints.value = app.backupVault.listRestorePoints()
                    _showSettingsSheet.value = false
                    showAlert("System Reset", "All local StudyCORTEX data has been cleared. A pre_reset restore point is available in Settings.")
                }
            }
        }
    }

    private suspend fun restoreCachedUpdateStateOffline() {
        val cachedJson = prefs.getCachedReleaseJson() ?: return
        val cachedRel = AppUpdateManager.decodeCachedReleaseJson(cachedJson, BuildConfig.VERSION_NAME) ?: return
        if (_updateUiState.value !is UpdateUiState.Idle) return
        val downloaded = withContext(Dispatchers.IO) {
            AppUpdateManager.findVerifiedDownloadedApk(app, cachedRel)
        }
        if (downloaded != null) {
            _updateUiState.value = UpdateUiState.ReadyToInstall(
                release = cachedRel,
                apkFile = downloaded,
                needsInstallPermission = !AppUpdateManager.canInstallPackages(app)
            )
        } else {
            val partial = withContext(Dispatchers.IO) {
                AppUpdateManager.getPartialDownloadBytes(app, cachedRel)
            }
            _updateUiState.value = UpdateUiState.Available(
                release = cachedRel,
                hasPartialDownload = partial > 0L,
                partialBytes = partial
            )
        }
    }

    private fun handleInstallerEvent(event: InstallerEvent) {
        val cur = _updateUiState.value
        val activeRel = when (cur) {
            is UpdateUiState.Installing -> cur.release to cur.apkFile
            is UpdateUiState.ReadyToInstall -> cur.release to cur.apkFile
            else -> null
        }
        when (event) {
            is InstallerEvent.PendingPrompt -> {
                // System confirmation dialog is open; keep Installing state
            }
            is InstallerEvent.NeedsUserConfirmation -> {
                if (activeRel != null) {
                    _updateUiState.value = UpdateUiState.ReadyToInstall(
                        release = activeRel.first,
                        apkFile = activeRel.second,
                        needsInstallPermission = false,
                        installErrorHint = "Tap Install Update Now to confirm installation.",
                        pendingConfirmationIntent = event.intent
                    )
                }
            }
            is InstallerEvent.Succeeded -> {
                pendingAutoInstallAfterPermission = false
            }
            is InstallerEvent.Cancelled -> {
                pendingAutoInstallAfterPermission = false
                if (activeRel != null) {
                    _updateUiState.value = UpdateUiState.ReadyToInstall(
                        release = activeRel.first,
                        apkFile = activeRel.second,
                        needsInstallPermission = false,
                        installErrorHint = "Installation cancelled. Tap Install Update Now whenever you're ready."
                    )
                }
            }
            is InstallerEvent.Failed -> {
                pendingAutoInstallAfterPermission = false
                if (activeRel != null) {
                    _updateUiState.value = UpdateUiState.ReadyToInstall(
                        release = activeRel.first,
                        apkFile = activeRel.second,
                        needsInstallPermission = false,
                        installErrorHint = "${event.reason} — Try \"Alternate Installer\" or \"Save APK\" below."
                    )
                } else {
                    showAlert("Update Install Issue", event.reason)
                }
            }
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        val cur = _updateUiState.value
        if (cur is UpdateUiState.Checking ||
            cur is UpdateUiState.Downloading ||
            cur is UpdateUiState.Verifying ||
            cur is UpdateUiState.Installing
        ) return
        if (!silent) {
            _updateUiState.value = UpdateUiState.Checking
        }
        viewModelScope.launch {
            val cachedEtag = if (silent) prefs.getCachedReleaseEtag() else null
            val cachedJson = prefs.getCachedReleaseJson()
            val outcome = AppUpdateManager.checkLatestRelease(
                currentVersion = BuildConfig.VERSION_NAME,
                forceNoCache = !silent,
                cachedEtag = cachedEtag,
                cachedJson = cachedJson,
                onCacheUpdate = { etag, rawJson ->
                    prefs.setCachedRelease(etag, rawJson)
                }
            )
            val now = System.currentTimeMillis()
            if (outcome !is ReleaseCheckOutcome.Failed) {
                prefs.setLastUpdateCheckMs(now)
            }
            when (outcome) {
                is ReleaseCheckOutcome.UpdateAvailable -> {
                    val rel = outcome.release
                    val downloaded = withContext(Dispatchers.IO) {
                        AppUpdateManager.findVerifiedDownloadedApk(app, rel)
                    }
                    if (downloaded != null) {
                        _updateUiState.value = UpdateUiState.ReadyToInstall(
                            release = rel,
                            apkFile = downloaded,
                            needsInstallPermission = !AppUpdateManager.canInstallPackages(app)
                        )
                    } else {
                        val partial = withContext(Dispatchers.IO) {
                            AppUpdateManager.getPartialDownloadBytes(app, rel)
                        }
                        _updateUiState.value = UpdateUiState.Available(
                            release = rel,
                            hasPartialDownload = partial > 0L,
                            partialBytes = partial
                        )
                    }
                    if (!silent && _dismissedBannerTag.value == rel.tagName) {
                        _dismissedBannerTag.value = ""
                    }
                }
                is ReleaseCheckOutcome.UpToDate -> {
                    if (!silent) {
                        _updateUiState.value = UpdateUiState.UpToDate(now, outcome.latestTag)
                    } else if (_updateUiState.value is UpdateUiState.Available) {
                        _updateUiState.value = UpdateUiState.Idle
                    }
                }
                is ReleaseCheckOutcome.Failed -> {
                    if (!silent) {
                        val fallbackRel = (cur as? UpdateUiState.Available)?.release
                            ?: (cur as? UpdateUiState.Error)?.cachedRelease
                        _updateUiState.value = UpdateUiState.Error(
                            message = outcome.message,
                            fallbackUrl = outcome.fallbackUrl,
                            cachedRelease = fallbackRel
                        )
                    }
                }
            }
        }
    }

    fun downloadUpdate(release: ReleaseInfo) = startOneTapUpdate(release, autoInstall = true)

    fun startOneTapUpdate(release: ReleaseInfo, autoInstall: Boolean = true) {
        val cur = _updateUiState.value
        if (cur is UpdateUiState.Downloading || cur is UpdateUiState.Verifying || cur is UpdateUiState.Installing) return
        updateDownloadJob?.cancel()
        val initialPartial = AppUpdateManager.getPartialDownloadBytes(app, release)
        _updateUiState.value = UpdateUiState.Downloading(
            release = release,
            progress = com.studycortex.pro.data.update.DownloadProgress(
                downloadedBytes = initialPartial,
                totalBytes = release.apkSizeBytes,
                percent = if (release.apkSizeBytes > 0L) {
                    ((initialPartial * 100L) / release.apkSizeBytes).toInt().coerceIn(0, 99)
                } else 0,
                bytesPerSecond = 0L,
                etaSeconds = null,
                resumedFromBytes = initialPartial
            )
        )
        updateDownloadJob = viewModelScope.launch {
            try {
                val res = AppUpdateManager.downloadAndVerifyApk(
                    context = app,
                    release = release,
                    onProgress = { progress ->
                        if (_updateUiState.value is UpdateUiState.Downloading) {
                            _updateUiState.value = UpdateUiState.Downloading(release, progress)
                        }
                    },
                    onVerifying = {
                        _updateUiState.value = UpdateUiState.Verifying(release)
                    }
                )
                res.onSuccess { apkFile ->
                    // Save a pre_update safety restore point before launching installer
                    try {
                        app.backupVault.writeCheckpointNow(
                            forceRestorePoint = true,
                            reasonTag = "pre_update_${release.versionName}"
                        )
                        _restorePoints.value = app.backupVault.listRestorePoints()
                    } catch (_: Exception) {}

                    val needsPerm = !AppUpdateManager.canInstallPackages(app)
                    _updateUiState.value = UpdateUiState.ReadyToInstall(release, apkFile, needsPerm)
                    if (autoInstall) {
                        if (_isAppForeground.value && !needsPerm) {
                            startPackageInstallerSession(release, apkFile)
                        } else if (!_isAppForeground.value) {
                            AppUpdateManager.postUpdateReadyNotification(app, release)
                        }
                    }
                }.onFailure { err ->
                    val partial = withContext(Dispatchers.IO) {
                        AppUpdateManager.getPartialDownloadBytes(app, release)
                    }
                    val suffix = if (partial > 0L) " (progress saved — tap Retry to resume)" else ""
                    _updateUiState.value = UpdateUiState.Error(
                        message = (err.message ?: "Failed to download update APK.") + suffix,
                        fallbackUrl = release.htmlUrl,
                        cachedRelease = release
                    )
                }
            } catch (_: CancellationException) {
                val partial = withContext(Dispatchers.IO) {
                    AppUpdateManager.getPartialDownloadBytes(app, release)
                }
                _updateUiState.value = UpdateUiState.Available(
                    release = release,
                    hasPartialDownload = partial > 0L,
                    partialBytes = partial
                )
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
    }

    private fun startPackageInstallerSession(release: ReleaseInfo, apkFile: java.io.File) {
        _updateUiState.value = UpdateUiState.Installing(release, apkFile)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                AppUpdateManager.installViaPackageInstallerSession(app, apkFile)
            }
            res.onFailure { err ->
                _updateUiState.value = UpdateUiState.ReadyToInstall(
                    release = release,
                    apkFile = apkFile,
                    needsInstallPermission = false,
                    installErrorHint = (err.message ?: "Could not start installer session.") + " — Try \"Alternate Installer\" below."
                )
            }
        }
    }

    fun launchInstallOrPermission(onLaunchIntent: (Intent) -> Unit) {
        val st = _updateUiState.value as? UpdateUiState.ReadyToInstall ?: return
        st.pendingConfirmationIntent?.let { confirmIntent ->
            try {
                onLaunchIntent(confirmIntent)
                _updateUiState.value = st.copy(pendingConfirmationIntent = null, installErrorHint = null)
                return
            } catch (_: Exception) {
                // Fall through to normal installer launch
            }
        }
        if (!AppUpdateManager.canInstallPackages(app)) {
            pendingAutoInstallAfterPermission = true
            _updateUiState.value = st.copy(needsInstallPermission = true, installErrorHint = null)
            try {
                onLaunchIntent(AppUpdateManager.buildAllowUnknownSourcesIntent(app))
            } catch (_: Exception) {
                pendingAutoInstallAfterPermission = false
                showAlert("Permission Required", "Enable \"Install unknown apps\" for StudyCORTEX Pro in Android Settings, then return and tap Install Update Now.")
            }
            return
        }
        startPackageInstallerSession(st.release, st.apkFile)
    }

    fun triggerClassicFallbackInstall(onLaunchIntent: (Intent) -> Unit) {
        val st = _updateUiState.value as? UpdateUiState.ReadyToInstall ?: return
        if (!AppUpdateManager.canInstallPackages(app)) {
            pendingAutoInstallAfterPermission = true
            try {
                onLaunchIntent(AppUpdateManager.buildAllowUnknownSourcesIntent(app))
            } catch (_: Exception) {
                pendingAutoInstallAfterPermission = false
                showAlert("Permission Required", "Enable \"Install unknown apps\" for StudyCORTEX Pro in Android Settings.")
            }
            return
        }
        try {
            onLaunchIntent(AppUpdateManager.buildClassicInstallApkIntent(app, st.apkFile))
        } catch (e: Exception) {
            showAlert("Alternate Installer Failed", e.message ?: "Could not launch classic installer. Try \"Save APK\" or open GitHub Releases.")
        }
    }

    fun exportDownloadedApkToUri(uri: Uri) {
        val st = _updateUiState.value as? UpdateUiState.ReadyToInstall ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(st.apkFile).use { input ->
                            input.copyTo(out, bufferSize = 32 * 1024)
                        }
                        out.flush()
                    } ?: error("Could not open selected destination.")
                }
            }
            res.onSuccess {
                showAlert("APK Saved", "Saved ${st.release.apkName} cleanly. Tap it from your Files app to install over the existing app without losing data.")
            }.onFailure { err ->
                showAlert("Save APK Failed", err.message ?: "Could not save APK file.")
            }
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAutoCheckUpdates(enabled)
        }
    }

    fun dismissHomeUpdateBanner(tagName: String, skipPermanently: Boolean = false) {
        _dismissedBannerTag.value = tagName
        if (skipPermanently) {
            viewModelScope.launch { prefs.setSkippedUpdateTag(tagName) }
        }
    }

    // ==================== MOCK TEST ENGINE ACTIONS ====================

    fun selectMockHistorySubTab(showHistory: Boolean) {
        _mockHistorySubTab.value = showHistory
    }

    fun openImportMockSheet() {
        _showImportMockSheet.value = true
    }

    fun closeImportMockSheet() {
        _showImportMockSheet.value = false
    }

    fun saveImportedMockTest(mockTest: MockTest, openStartImmediately: Boolean) {
        viewModelScope.launch {
            repository.saveOrUpdateMockTest(mockTest)
            _showImportMockSheet.value = false
            _mockHistorySubTab.value = false
            if (openStartImmediately) {
                _mockStartSheet.value = MockStartSheetState(mockTest, MockRunModes.EXAM)
            }
        }
    }

    fun openMockStartSheet(mockTest: MockTest, initialMode: String = MockRunModes.EXAM) {
        _mockStartSheet.value = MockStartSheetState(mockTest, initialMode)
    }

    fun closeMockStartSheet() {
        _mockStartSheet.value = null
    }

    private fun persistActiveMockAsync(state: ActiveMockSessionState?) {
        viewModelScope.launch {
            mockPersistMutex.withLock {
                // Always write the freshest in-memory snapshot so out-of-order jobs never clobber edits
                prefs.setActiveMockSession(_activeMockSession.value ?: state.takeIf { _activeMockSession.value != null })
            }
        }
    }

    fun launchMockSession(
        mockTest: MockTest,
        mode: String,
        durationMin: Int,
        shuffleQuestions: Boolean,
        subsetQuestions: List<MockQuestion>? = null,
        titleSuffix: String = ""
    ) {
        val startNew = {
            val baseQuestions = subsetQuestions ?: mockTest.questions
            val orderedQuestions = if (shuffleQuestions) baseQuestions.shuffled() else baseQuestions
            if (orderedQuestions.isEmpty()) {
                showAlert("Empty Test", "This mock test has no questions to run.")
            } else {
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                val cleanMode = if (mode == MockRunModes.PRACTICE) MockRunModes.PRACTICE else MockRunModes.EXAM
                val effectiveTitle = if (titleSuffix.isNotBlank()) "${mockTest.title} ($titleSuffix)" else mockTest.title
                val newSession = ActiveMockSessionState(
                    sessionId = NormalizationEngine.generateId("mses"),
                    mockTestId = mockTest.id,
                    titleSnapshot = effectiveTitle,
                    subjectSnapshot = mockTest.subject,
                    categorySnapshot = mockTest.category,
                    mode = cleanMode,
                    durationSec = (durationMin.coerceIn(1, 360) * 60L),
                    defaultPositiveMarks = mockTest.positiveMarks,
                    defaultNegativeMarks = mockTest.negativeMarks,
                    isSubsetRetry = subsetQuestions != null,
                    questionsSnapshot = orderedQuestions,
                    responses = emptyMap(),
                    currentIndex = 0,
                    startWallMs = nowWall,
                    lastResumeWallMs = nowWall,
                    lastResumeElapsedRealtimeMs = nowElapsed,
                    bootId = StudyTimerForegroundService.currentBootId(app),
                    accumulatedSeconds = 0L,
                    isPaused = false
                )
                _mockStartSheet.value = null
                _viewingMockAttemptTarget.value = null
                _practiceMistakeSavedQIds.value = emptySet()
                _activeMockSession.value = newSession
                _liveMockElapsedSeconds.value = 0L
                _isMockRunnerOpen.value = true
                persistActiveMockAsync(newSession)
            }
        }

        val existing = _activeMockSession.value
        if (existing != null) {
            showConfirm(
                title = "Replace Active Mock Test?",
                message = "\"${existing.titleSnapshot}\" (${existing.answeredCount}/${existing.questionsSnapshot.size} answered) is still in progress. Discard it and start \"${mockTest.title}\"?",
                confirmLabel = "Replace & Start",
                isDestructive = true
            ) { startNew() }
        } else {
            startNew()
        }
    }

    fun resumeActiveMock() {
        val cur = _activeMockSession.value ?: return
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val bootId = StudyTimerForegroundService.currentBootId(app)
        val elapsed = cur.computeElapsedSeconds(nowWall, nowElapsed, bootId)
        _liveMockElapsedSeconds.value = elapsed
        if (cur.mode == MockRunModes.EXAM && elapsed >= cur.durationSec) {
            submitActiveMockTest(autoSubmittedByTimer = true)
            return
        }
        val resumed = if (cur.isPaused) {
            cur.copy(
                isPaused = false,
                lastResumeWallMs = nowWall,
                lastResumeElapsedRealtimeMs = nowElapsed,
                bootId = bootId
            )
        } else {
            cur
        }
        _activeMockSession.value = resumed
        _liveMockElapsedSeconds.value = elapsed
        _isMockRunnerOpen.value = true
        persistActiveMockAsync(resumed)
    }

    fun minimizeActiveMockRunner() {
        val cur = _activeMockSession.value
        if (cur != null && !cur.isPaused) {
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            val bootId = StudyTimerForegroundService.currentBootId(app)
            val elapsed = cur.computeElapsedSeconds(nowWall, nowElapsed, bootId)
            val paused = cur.copy(
                isPaused = true,
                accumulatedSeconds = elapsed
            )
            _activeMockSession.value = paused
            _liveMockElapsedSeconds.value = elapsed
            _isMockRunnerOpen.value = false
            persistActiveMockAsync(paused)
        } else {
            _isMockRunnerOpen.value = false
            persistActiveMockAsync(cur)
        }
    }

    fun discardActiveMockWithConfirm() {
        val cur = _activeMockSession.value ?: return
        showConfirm(
            title = "Discard In-Progress Mock?",
            message = "Discard unfinished attempt for \"${cur.titleSnapshot}\" (${cur.answeredCount}/${cur.questionsSnapshot.size} answered)?",
            confirmLabel = "Discard",
            isDestructive = true
        ) {
            _isMockRunnerOpen.value = false
            _activeMockSession.value = null
            _liveMockElapsedSeconds.value = 0L
            _practiceMistakeSavedQIds.value = emptySet()
            viewModelScope.launch {
                mockPersistMutex.withLock {
                    prefs.setActiveMockSession(null)
                }
            }
        }
    }

    fun selectMockQuestionIndex(index: Int) {
        val cur = _activeMockSession.value ?: return
        if (cur.questionsSnapshot.isEmpty()) return
        val nextIdx = index.coerceIn(0, cur.questionsSnapshot.lastIndex)
        if (nextIdx == cur.currentIndex) return
        val updated = cur.copy(currentIndex = nextIdx)
        _activeMockSession.value = updated
        persistActiveMockAsync(updated)
    }

    private inline fun mutateQuestionResponse(
        questionId: String,
        transform: (MockQuestionResponse) -> MockQuestionResponse
    ) {
        val cur = _activeMockSession.value ?: return
        val prev = cur.responses[questionId] ?: MockQuestionResponse(questionId = questionId)
        val nextResp = transform(prev)
        val nextMap = cur.responses.toMutableMap().apply { put(questionId, nextResp) }
        val updated = cur.copy(responses = nextMap)
        _activeMockSession.value = updated
        persistActiveMockAsync(updated)
    }

    fun toggleMockOption(questionId: String, optionIndex: Int, isMulti: Boolean) {
        mutateQuestionResponse(questionId) { prev ->
            if (prev.practiceChecked) return@mutateQuestionResponse prev
            val nextOpts = if (isMulti) {
                if (optionIndex in prev.selectedOptions) {
                    prev.selectedOptions.filterNot { it == optionIndex }
                } else {
                    (prev.selectedOptions + optionIndex).distinct().sorted()
                }
            } else {
                if (prev.selectedOptions.size == 1 && prev.selectedOptions[0] == optionIndex) {
                    emptyList()
                } else {
                    listOf(optionIndex)
                }
            }
            prev.copy(selectedOptions = nextOpts)
        }
    }

    fun updateMockNumerical(questionId: String, value: String) {
        mutateQuestionResponse(questionId) { prev ->
            if (prev.practiceChecked) return@mutateQuestionResponse prev
            prev.copy(numericalInput = value)
        }
    }

    fun clearMockResponse(questionId: String) {
        mutateQuestionResponse(questionId) { prev ->
            if (prev.practiceChecked) return@mutateQuestionResponse prev
            prev.copy(selectedOptions = emptyList(), numericalInput = "")
        }
    }

    fun toggleMockMarkReview(questionId: String) {
        mutateQuestionResponse(questionId) { prev ->
            prev.copy(markedForReview = !prev.markedForReview)
        }
    }

    fun checkMockPracticeAnswer(questionId: String) {
        mutateQuestionResponse(questionId) { prev ->
            prev.copy(practiceChecked = true)
        }
    }

    fun togglePausePracticeMock() {
        val cur = _activeMockSession.value ?: return
        if (cur.mode == MockRunModes.EXAM) return
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val bootId = StudyTimerForegroundService.currentBootId(app)
        val updated = if (cur.isPaused) {
            cur.copy(
                isPaused = false,
                lastResumeWallMs = nowWall,
                lastResumeElapsedRealtimeMs = nowElapsed,
                bootId = bootId
            )
        } else {
            val elapsed = cur.computeElapsedSeconds(nowWall, nowElapsed, bootId)
            cur.copy(isPaused = true, accumulatedSeconds = elapsed)
        }
        _activeMockSession.value = updated
        refreshMockElapsedNow(updated)
        persistActiveMockAsync(updated)
    }

    fun savePracticeQuestionToMistakes(
        questionIndex1Based: Int,
        question: MockQuestion,
        eval: MockTestEngine.QuestionEvaluation
    ) {
        val cur = _activeMockSession.value ?: return
        if (question.id in _practiceMistakeSavedQIds.value) return
        _practiceMistakeSavedQIds.value = _practiceMistakeSavedQIds.value + question.id
        val todayStr = NormalizationEngine.formatLocalDate(_realToday.value)
        viewModelScope.launch {
            repository.syncMockQuestionToMistake(
                attemptId = null,
                testTitle = cur.titleSnapshot,
                fallbackSubject = cur.subjectSnapshot,
                dateStr = todayStr,
                questionIndex1Based = questionIndex1Based,
                question = question,
                evaluation = eval
            )
        }
    }

    fun submitActiveMockTest(autoSubmittedByTimer: Boolean = false) {
        viewModelScope.launch {
            mockSubmitMutex.withLock {
                val cur = _activeMockSession.value ?: return@withLock
                val nowWall = System.currentTimeMillis()
                val elapsed = cur.computeElapsedSeconds(
                    nowWallMs = nowWall,
                    nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                    currentBootId = StudyTimerForegroundService.currentBootId(app)
                )
                val finalDurationSec = if (cur.mode == MockRunModes.EXAM) {
                    elapsed.coerceIn(1L, cur.durationSec).toInt()
                } else {
                    elapsed.coerceAtLeast(1L).toInt()
                }
                val savedPracticeMistakes = _practiceMistakeSavedQIds.value.toList()
                val builtAttempt = MockTestEngine.buildAttemptFromSession(
                    mockTestId = cur.mockTestId,
                    testTitle = cur.titleSnapshot,
                    subject = cur.subjectSnapshot,
                    dateStr = NormalizationEngine.formatLocalDate(LocalDate.now()),
                    timestampMs = nowWall,
                    mode = cur.mode,
                    defaultPosMarks = cur.defaultPositiveMarks,
                    defaultNegMarks = cur.defaultNegativeMarks,
                    durationTakenSec = finalDurationSec,
                    questions = cur.questionsSnapshot,
                    responses = cur.responses
                ).copy(syncedMistakeQIds = savedPracticeMistakes)

                _isMockRunnerOpen.value = false
                _activeMockSession.value = null
                _liveMockElapsedSeconds.value = 0L
                _practiceMistakeSavedQIds.value = emptySet()
                mockPersistMutex.withLock {
                    prefs.setActiveMockSession(null)
                }

                repository.saveOrUpdateMockAttempt(builtAttempt)
                _viewingMockAttemptTarget.value = builtAttempt
                if (autoSubmittedByTimer) {
                    showAlert(
                        "Time's Up — Test Submitted",
                        "Exam countdown reached 00:00. Your saved answers have been submitted automatically."
                    )
                }
            }
        }
    }

    fun openMockAttemptResult(attempt: MockTestAttempt) {
        _viewingMockAttemptTarget.value = attempt
    }

    fun closeMockAttemptResult() {
        _viewingMockAttemptTarget.value = null
    }

    fun syncMockAttemptToTests(attempt: MockTestAttempt) {
        viewModelScope.launch {
            val updated = repository.syncMockAttemptToTestRecord(attempt.id, _realToday.value)
            if (updated != null) {
                _viewingMockAttemptTarget.value = updated
            }
        }
    }

    fun addAttemptQuestionToMistakes(
        attempt: MockTestAttempt,
        questionIndex1Based: Int,
        question: MockQuestion,
        eval: MockTestEngine.QuestionEvaluation
    ) {
        viewModelScope.launch {
            val updated = repository.syncMockQuestionToMistake(
                attemptId = attempt.id,
                testTitle = attempt.testTitle,
                fallbackSubject = attempt.subject,
                dateStr = attempt.date,
                questionIndex1Based = questionIndex1Based,
                question = question,
                evaluation = eval
            )
            if (updated != null && _viewingMockAttemptTarget.value?.id == updated.id) {
                _viewingMockAttemptTarget.value = updated
            }
        }
    }

    fun retakeFromAttempt(attempt: MockTestAttempt) {
        val libraryTest = appState.value.mockTests.firstOrNull { it.id == attempt.mockTestId }
        val targetTest = libraryTest ?: MockTest(
            id = attempt.mockTestId,
            title = attempt.testTitle,
            subject = attempt.subject,
            category = NormalizationEngine.inferSubjectCategory(attempt.subject, appState.value),
            createdDate = attempt.date,
            durationMin = (attempt.questionsSnapshot.size * 2).coerceIn(10, 180),
            positiveMarks = attempt.defaultPositiveMarks,
            negativeMarks = attempt.defaultNegativeMarks,
            questions = attempt.questionsSnapshot
        )
        _viewingMockAttemptTarget.value = null
        _mockStartSheet.value = MockStartSheetState(targetTest, attempt.mode)
    }

    fun retryMissedQuestionsFromAttempt(attempt: MockTestAttempt, missedQuestions: List<MockQuestion>) {
        if (missedQuestions.isEmpty()) return
        val baseTest = appState.value.mockTests.firstOrNull { it.id == attempt.mockTestId } ?: MockTest(
            id = attempt.mockTestId,
            title = attempt.testTitle,
            subject = attempt.subject,
            category = NormalizationEngine.inferSubjectCategory(attempt.subject, appState.value),
            createdDate = attempt.date,
            durationMin = (missedQuestions.size * 2).coerceIn(5, 120),
            positiveMarks = attempt.defaultPositiveMarks,
            negativeMarks = attempt.defaultNegativeMarks,
            questions = missedQuestions
        )
        launchMockSession(
            mockTest = baseTest,
            mode = MockRunModes.PRACTICE,
            durationMin = (missedQuestions.size * 2).coerceIn(5, 120),
            shuffleQuestions = false,
            subsetQuestions = missedQuestions,
            titleSuffix = "Missed ${missedQuestions.size} Qs"
        )
    }

    fun deleteMockTest(mockTest: MockTest) {
        showConfirm(
            title = "Delete Mock Test?",
            message = "Remove \"${mockTest.title}\" (${mockTest.questions.size} questions) from your Test Library? Past attempt records in History are preserved.",
            confirmLabel = "Delete",
            isDestructive = true
        ) {
            viewModelScope.launch {
                if (_mockStartSheet.value?.mockTest?.id == mockTest.id) {
                    _mockStartSheet.value = null
                }
                if (_activeMockSession.value?.mockTestId == mockTest.id) {
                    _isMockRunnerOpen.value = false
                    _activeMockSession.value = null
                    _liveMockElapsedSeconds.value = 0L
                }
                repository.deleteMockTest(mockTest.id)
            }
        }
    }

    fun deleteMockAttempt(attempt: MockTestAttempt) {
        showConfirm(
            title = "Delete Attempt Record?",
            message = "Delete attempt history for \"${attempt.testTitle}\" (${attempt.date})?",
            confirmLabel = "Delete",
            isDestructive = true
        ) {
            viewModelScope.launch {
                if (_viewingMockAttemptTarget.value?.id == attempt.id) {
                    _viewingMockAttemptTarget.value = null
                }
                repository.deleteMockAttempt(attempt.id)
            }
        }
    }

    val repositoryRef get() = repository
    val prefsRef get() = prefs
}
