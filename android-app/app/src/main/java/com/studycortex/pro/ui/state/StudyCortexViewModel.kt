package com.studycortex.pro.ui.state

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.studycortex.pro.StudyCortexApplication
import com.studycortex.pro.data.backup.RestorePointInfo
import com.studycortex.pro.data.preferences.ReminderPreferences
import com.studycortex.pro.data.update.AppUpdateManager
import com.studycortex.pro.data.update.ReleaseCheckOutcome
import com.studycortex.pro.data.update.ReleaseInfo
import com.studycortex.pro.data.update.UpdateUiState
import com.studycortex.pro.worker.DailyReminderWorker
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.engine.ReportAnalyticsEngine
import com.studycortex.pro.domain.engine.SmartPlanEngine
import com.studycortex.pro.domain.model.ActiveStudySessionState
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.DoubtItem
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.GoalItem
import com.studycortex.pro.domain.model.MistakeEntry
import com.studycortex.pro.domain.model.PlannedSession
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.domain.model.TestRecord
import com.studycortex.pro.service.StudyTimerForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

enum class MainTab { HOME, STUDY, PROGRESS, REVISION, HUB }

enum class StudySubTab { LOGS, BACKLOG }

enum class RevSubTab { DUE, UPCOMING }

enum class HubSubTab { PROBLEMS, TESTS, MISTAKES, DOUBTS, CALENDAR, REPORTS }

enum class SessionSheetMode { DEFAULT, PLAN, COMPLETE, EDIT }

data class SessionSheetState(
    val mode: SessionSheetMode,
    val editingSession: StudySession? = null,
    val editingPlan: PlannedSession? = null,
    val prefillSubject: String = "",
    val prefillTopic: String = "",
    val prefillChapter: String = "General",
    val prefillCategory: String = "SCHOOL",
    val prefillDuration: Int = 45,
    val prefillType: String = "New learning",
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
    private var updateDownloadJob: Job? = null

    val appState: StateFlow<AppStateSnapshot> = repository.stateFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppStateSnapshot()
    )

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
        get() = _showSearchOverlay.value ||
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
            AppUpdateManager.cleanupStaleApks(app)
            val now = System.currentTimeMillis()
            if (now - prefs.getLastUpdateCheckMs() >= AppUpdateManager.AUTO_CHECK_INTERVAL_MS) {
                checkForUpdates(silent = true)
            }
        }

        // Foreground-only 1s ticker — zero background CPU usage!
        viewModelScope.launch {
            combine(activeSession, _isAppForeground) { session, fg -> session to fg }
                .collect { (session, fg) ->
                    if (session == null) {
                        _liveElapsedSeconds.value = 0L
                        return@collect
                    }
                    refreshElapsedNow(session)
                    if (!fg || session.isPaused) return@collect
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
    }

    private fun refreshElapsedNow(session: ActiveStudySessionState) {
        _liveElapsedSeconds.value = session.computeElapsedSeconds(
            nowWallMs = System.currentTimeMillis(),
            nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
            currentBootId = StudyTimerForegroundService.currentBootId(app)
        )
    }

    fun setAppForeground(foreground: Boolean) {
        _isAppForeground.value = foreground
        if (foreground) {
            onResumeDateCheck()
            activeSession.value?.let { refreshElapsedNow(it) }
            val uState = _updateUiState.value
            if (uState is UpdateUiState.ReadyToInstall && uState.needsInstallPermission) {
                if (AppUpdateManager.canInstallPackages(app)) {
                    _updateUiState.value = uState.copy(needsInstallPermission = false)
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
    fun openSettings() { _showSettingsSheet.value = true }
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
            prefillDuration = session.actualMin,
            prefillType = session.type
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
            prefillDuration = plan.dur,
            prefillType = plan.type
        )
    }

    fun openCompleteTimerSheet() {
        val active = activeSession.value ?: return
        val elapsedMin = ((_liveElapsedSeconds.value + 30L) / 60L).toInt().coerceAtLeast(1)
        _sessionSheet.value = SessionSheetState(
            mode = SessionSheetMode.COMPLETE,
            prefillSubject = active.subj,
            prefillTopic = active.topic,
            prefillChapter = active.chapter,
            prefillCategory = active.category,
            prefillDuration = elapsedMin,
            prefillType = active.type,
            matchesActiveSession = true
        )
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
        val begin = {
            viewModelScope.launch {
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                val session = ActiveStudySessionState(
                    subj = item.subj,
                    topic = item.topic,
                    chapter = item.chapter.ifBlank { "General" },
                    category = item.category.ifBlank { "SCHOOL" }.uppercase(),
                    plannedMin = item.dur.coerceAtLeast(1),
                    type = item.type.ifBlank { "New learning" },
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
        if (current != null && (current.subj != item.subj || current.topic != item.topic)) {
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
            repository.savePlannedSession(plan)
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
                    StudyTimerForegroundService.stop(app)
                    _restorePoints.value = app.backupVault.listRestorePoints()
                    _showSettingsSheet.value = false
                    showAlert("System Reset", "All local StudyCORTEX data has been cleared. A pre_reset restore point is available in Settings.")
                }
            }
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        val cur = _updateUiState.value
        if (cur is UpdateUiState.Checking || cur is UpdateUiState.Downloading) return
        if (!silent) {
            _updateUiState.value = UpdateUiState.Checking
        }
        viewModelScope.launch {
            val outcome = AppUpdateManager.checkLatestRelease()
            val now = System.currentTimeMillis()
            if (outcome !is ReleaseCheckOutcome.Failed) {
                prefs.setLastUpdateCheckMs(now)
            }
            when (outcome) {
                is ReleaseCheckOutcome.UpdateAvailable -> {
                    _updateUiState.value = UpdateUiState.Available(outcome.release)
                }
                is ReleaseCheckOutcome.UpToDate -> {
                    if (!silent) {
                        _updateUiState.value = UpdateUiState.UpToDate(now)
                    } else if (_updateUiState.value is UpdateUiState.Available) {
                        _updateUiState.value = UpdateUiState.Idle
                    }
                }
                is ReleaseCheckOutcome.Failed -> {
                    if (!silent) {
                        _updateUiState.value = UpdateUiState.Error(outcome.message, outcome.fallbackUrl)
                    }
                }
            }
        }
    }

    fun downloadUpdate(release: ReleaseInfo) {
        if (_updateUiState.value is UpdateUiState.Downloading) return
        updateDownloadJob?.cancel()
        _updateUiState.value = UpdateUiState.Downloading(release, 0)
        updateDownloadJob = viewModelScope.launch {
            try {
                val res = AppUpdateManager.downloadAndVerifyApk(app, release) { pct ->
                    if (_updateUiState.value is UpdateUiState.Downloading) {
                        _updateUiState.value = UpdateUiState.Downloading(release, pct)
                    }
                }
                res.onSuccess { apkFile ->
                    val needsPerm = !AppUpdateManager.canInstallPackages(app)
                    _updateUiState.value = UpdateUiState.ReadyToInstall(release, apkFile, needsPerm)
                }.onFailure { err ->
                    _updateUiState.value = UpdateUiState.Error(
                        err.message ?: "Failed to download update APK.",
                        release.htmlUrl
                    )
                }
            } catch (_: CancellationException) {
                _updateUiState.value = UpdateUiState.Available(release)
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
    }

    fun launchInstallOrPermission(onLaunchIntent: (Intent) -> Unit) {
        val st = _updateUiState.value as? UpdateUiState.ReadyToInstall ?: return
        if (!AppUpdateManager.canInstallPackages(app)) {
            _updateUiState.value = st.copy(needsInstallPermission = true)
            try {
                onLaunchIntent(AppUpdateManager.buildAllowUnknownSourcesIntent(app))
            } catch (_: Exception) {
                showAlert("Permission Required", "Enable \"Install unknown apps\" for StudyCORTEX Pro in Android Settings, then return and tap Install Update.")
            }
            return
        }
        try {
            onLaunchIntent(AppUpdateManager.buildInstallApkIntent(app, st.apkFile))
        } catch (e: Exception) {
            showAlert("Install Failed", e.message ?: "Could not launch Android installer. You can download the APK from GitHub Releases.")
        }
    }

    val repositoryRef get() = repository
    val prefsRef get() = prefs
}
