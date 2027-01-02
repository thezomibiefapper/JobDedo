package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.JobAlertRepository
import com.example.data.ai.AiStrategistRequest
import com.example.data.ai.ExamCycleForecast
import com.example.data.ai.ExamCycleForecastRequest
import com.example.data.ai.ExamStrategistBrief
import com.example.data.model.DeadlineRowUi
import com.example.data.model.ExamHubUi
import com.example.data.model.ExamOverlapEngine
import com.example.data.model.ExamSkillDomain
import com.example.data.model.FamilySummaryUi
import com.example.data.model.NoticeDetailUi
import com.example.data.model.NoticeListItemUi
import com.example.data.model.ReviewNoticeItemUi
import com.example.data.model.RevisionEntity
import com.example.data.model.SourceEntity
import com.example.data.model.StudentProfile
import com.example.data.model.TickerItemUi
import com.example.data.model.WatchEntity
import com.example.data.cloud.CloudUserProfileDoc
import com.example.data.cloud.GoogleSheetLeadSync
import com.example.data.cloud.SheetLoginPayload
import com.example.notify.IstTime
import com.example.ui.components.ExamSheetTarget
import com.example.ui.components.ReminderSheetRequest
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val VM_AI_TAG = "JobAlertAiVM"

sealed interface AiBriefUiState {
    data object Idle : AiBriefUiState
    data class Loading(val request: AiStrategistRequest) : AiBriefUiState
    data class Streaming(val request: AiStrategistRequest, val receivedChars: Int) : AiBriefUiState
    data class Success(val request: AiStrategistRequest, val brief: ExamStrategistBrief) : AiBriefUiState
    data class Error(val request: AiStrategistRequest, val message: String) : AiBriefUiState
}

sealed interface CycleForecastUiState {
    data object Idle : CycleForecastUiState
    data class Loading(val request: ExamCycleForecastRequest) : CycleForecastUiState
    data class Streaming(val request: ExamCycleForecastRequest, val receivedChars: Int) : CycleForecastUiState
    data class Success(val request: ExamCycleForecastRequest, val forecast: ExamCycleForecast) : CycleForecastUiState
    data class Error(val request: ExamCycleForecastRequest, val message: String) : CycleForecastUiState
}

data class CloudSyncUiState(
    val isSignedIn: Boolean = false,
    val uid: String? = null,
    val userEmail: String? = null,
    val userName: String? = null,
    val isSyncing: Boolean = false,
    val statusText: String = "Local-only mode (optional Google Cloud Sync)",
    val lastError: String? = null
)

class JobAlertViewModel(
    private val repository: JobAlertRepository,
    private val freshGoogleIdTokenProvider: suspend () -> String? = { null }
) : ViewModel() {

    val deadlines: StateFlow<List<DeadlineRowUi>> = repository.observeUpcomingDeadlines()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentNotices: StateFlow<List<NoticeListItemUi>> = repository.observeRecentNotices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val families: StateFlow<List<FamilySummaryUi>> = repository.observeFamilySummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sources: StateFlow<List<SourceEntity>> = repository.observeSources()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watches: StateFlow<List<WatchEntity>> = repository.observeWatches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reviewQueue: StateFlow<List<ReviewNoticeItemUi>> = repository.observeReviewQueue()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val revisions: StateFlow<List<RevisionEntity>> = repository.observeRecentRevisions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tickerItems: StateFlow<List<TickerItemUi>> = repository.observeTickerItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isNightMode: StateFlow<Boolean> = repository.isNightMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val lastScanLabel: StateFlow<String> = repository.lastScanLabel
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "Ready · tap refresh")

    val studentProfile: StateFlow<StudentProfile> = repository.studentProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StudentProfile())

    val completedSyllabusUnits: StateFlow<Set<String>> = repository.completedSyllabusUnits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val remoteCatalogUrl: StateFlow<String> = repository.remoteCatalogUrl
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val isOperatorMode: StateFlow<Boolean> = repository.isOperatorMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    // Null while DataStore resolves initial value so returning users never see an onboarding flash
    val hasCompletedOnboarding: StateFlow<Boolean?> = repository.hasCompletedOnboarding
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // Null while DataStore resolves initial value so signed-out users who already skipped never see a login flash
    val hasSkippedLoginPrompt: StateFlow<Boolean?> = repository.hasSkippedLoginPrompt
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val primaryTargetFamilyId: StateFlow<String?> = repository.primaryTargetFamilyId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val studiedDomains: StateFlow<Set<ExamSkillDomain>> = repository.studiedDomains
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _aiBriefState = MutableStateFlow<AiBriefUiState>(AiBriefUiState.Idle)
    val aiBriefState: StateFlow<AiBriefUiState> = _aiBriefState.asStateFlow()
    private var aiBriefJob: Job? = null

    private val _cycleForecastState = MutableStateFlow<CycleForecastUiState>(CycleForecastUiState.Idle)
    val cycleForecastState: StateFlow<CycleForecastUiState> = _cycleForecastState.asStateFlow()
    private var cycleForecastJob: Job? = null

    private val _eligibleOnly = MutableStateFlow(false)
    val eligibleOnly: StateFlow<Boolean> = _eligibleOnly.asStateFlow()

    private val _eligibilitySheetTarget = MutableStateFlow<ExamSheetTarget?>(null)
    val eligibilitySheetTarget: StateFlow<ExamSheetTarget?> = _eligibilitySheetTarget.asStateFlow()

    private val _syllabusSheetTarget = MutableStateFlow<ExamSheetTarget?>(null)
    val syllabusSheetTarget: StateFlow<ExamSheetTarget?> = _syllabusSheetTarget.asStateFlow()

    private val _selectedCategory = MutableStateFlow("all")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _selectedSector = MutableStateFlow<String?>(null)
    val selectedSector: StateFlow<String?> = _selectedSector.asStateFlow()

    private val _selectedStateCode = MutableStateFlow<String?>(null)
    val selectedStateCode: StateFlow<String?> = _selectedStateCode.asStateFlow()

    private val _selectedQualification = MutableStateFlow<String?>(null)
    val selectedQualification: StateFlow<String?> = _selectedQualification.asStateFlow()

    private val _selectedApplicationMode = MutableStateFlow<String?>(null)
    val selectedApplicationMode: StateFlow<String?> = _selectedApplicationMode.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanProgressMessage = MutableStateFlow<String?>(null)
    val scanProgressMessage: StateFlow<String?> = _scanProgressMessage.asStateFlow()

    private val _reminderRequest = MutableStateFlow<ReminderSheetRequest?>(null)
    val reminderRequest: StateFlow<ReminderSheetRequest?> = _reminderRequest.asStateFlow()

    private val _isSearchOpen = MutableStateFlow(false)
    val isSearchOpen: StateFlow<Boolean> = _isSearchOpen.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _cloudSyncState = MutableStateFlow(CloudSyncUiState())
    val cloudSyncState: StateFlow<CloudSyncUiState> = _cloudSyncState.asStateFlow()

    private val _isAccountSheetOpen = MutableStateFlow(false)
    val isAccountSheetOpen: StateFlow<Boolean> = _isAccountSheetOpen.asStateFlow()

    private val _pendingBookmarkRequest = MutableStateFlow<ReminderSheetRequest?>(null)
    val pendingBookmarkRequest: StateFlow<ReminderSheetRequest?> = _pendingBookmarkRequest.asStateFlow()

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    private val _ownerWebhookUrl = MutableStateFlow("")
    val ownerWebhookUrl: StateFlow<String> = _ownerWebhookUrl.asStateFlow()

    private val _ownerSheetEnabled = MutableStateFlow(false)
    val ownerSheetEnabled: StateFlow<Boolean> = _ownerSheetEnabled.asStateFlow()

    private val _registeredUsers = MutableStateFlow<List<CloudUserProfileDoc>>(emptyList())
    val registeredUsers: StateFlow<List<CloudUserProfileDoc>> = _registeredUsers.asStateFlow()

    private val _isLoadingOwnerUsers = MutableStateFlow(false)
    val isLoadingOwnerUsers: StateFlow<Boolean> = _isLoadingOwnerUsers.asStateFlow()

    private val _isTestingSheet = MutableStateFlow(false)
    val isTestingSheet: StateFlow<Boolean> = _isTestingSheet.asStateFlow()

    private var cloudObserverJob: Job? = null
    private var foregroundPulseJob: Job? = null
    @Volatile
    private var lastRemoteSyncAttemptMs: Long = 0L

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureSeeded()
        }
    }

    /**
     * Runs an independent 5-minute direct sync pulse while the app is visible in the foreground.
     * Stopped immediately on onStop() so background work stays solely in OS-managed WorkManager (15m floor).
     */
    fun startForegroundSyncPulse() {
        if (foregroundPulseJob?.isActive == true) return
        foregroundPulseJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                refreshRemoteFeedOnForeground(foregroundPulse = true)
                kotlinx.coroutines.delay(FOREGROUND_PULSE_INTERVAL_MS)
            }
        }
    }

    fun stopForegroundSyncPulse() {
        foregroundPulseJob?.cancel()
        foregroundPulseJob = null
    }

    /**
     * Quiet immediate sync triggered on app open / foreground pulse.
     * Debounced to avoid duplicate calls within 30 seconds and never overlaps manual sync.
     */
    fun refreshRemoteFeedOnForeground(foregroundPulse: Boolean = false) {
        if (_isScanning.value) return
        val nowMs = System.currentTimeMillis()
        if (lastRemoteSyncAttemptMs > 0L && nowMs - lastRemoteSyncAttemptMs < FOREGROUND_SYNC_DEBOUNCE_MS) {
            return
        }
        lastRemoteSyncAttemptMs = nowMs
        viewModelScope.launch(Dispatchers.IO) {
            if (_isScanning.value) return@launch
            try {
                repository.runRemoteFeedSync(foregroundPulse = foregroundPulse)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(VM_AI_TAG, "Quiet foreground feed sync failed: ${e.message?.take(120)}")
            }
        }
    }

    fun observeExamHub(familyIdOrSlug: String): Flow<ExamHubUi?> =
        repository.observeExamHub(familyIdOrSlug)

    fun observeNoticeDetail(slugOrId: String): Flow<NoticeDetailUi?> =
        repository.observeNoticeDetail(slugOrId)

    fun setCategory(category: String) {
        _selectedCategory.value = category
    }

    fun setSector(sector: String?) {
        _selectedSector.value = sector
    }

    fun setStateCode(code: String?) {
        _selectedStateCode.value = code
    }

    fun setQualification(qual: String?) {
        _selectedQualification.value = qual
    }

    fun setApplicationMode(mode: String?) {
        _selectedApplicationMode.value = mode
    }

    fun resetBoardFilters() {
        _selectedCategory.value = "all"
        _selectedSector.value = null
        _selectedStateCode.value = null
        _selectedQualification.value = null
        _selectedApplicationMode.value = null
        _eligibleOnly.value = false
    }

    fun toggleEligibleOnly() {
        _eligibleOnly.value = !_eligibleOnly.value
    }

    fun openEligibilitySheet(target: ExamSheetTarget) {
        _eligibilitySheetTarget.value = target
    }

    fun dismissEligibilitySheet() {
        _eligibilitySheetTarget.value = null
    }

    fun openSyllabusSheet(target: ExamSheetTarget) {
        _syllabusSheetTarget.value = target
    }

    fun dismissSyllabusSheet() {
        _syllabusSheetTarget.value = null
    }

    fun saveStudentProfile(profile: StudentProfile) {
        viewModelScope.launch {
            repository.saveStudentProfile(profile)
            if (primaryTargetFamilyId.value.isNullOrBlank()) {
                val suggested = ExamOverlapEngine.suggestDefaultTarget(profile, deadlines.value)
                repository.setPrimaryTargetFamilyId(suggested)
            }
            // Keep Firestore user profile & Google Sheet row updated when signed in
            val user = Firebase.auth.currentUser
            if (user != null && !user.email.isNullOrBlank()) {
                syncUserProfileAndGoogleSheet(
                    email = user.email!!,
                    displayName = user.displayName.orEmpty(),
                    photoUrl = user.photoUrl?.toString(),
                    profile = profile
                )
            }
            showToast("Profile saved · Eligible Radar updated")
        }
    }

    fun completeOnboarding(profile: StudentProfile) {
        viewModelScope.launch {
            repository.saveStudentProfile(profile)
            val suggested = ExamOverlapEngine.suggestDefaultTarget(profile, deadlines.value)
            repository.setPrimaryTargetFamilyId(suggested)
            _eligibleOnly.value = true
            showToast("Radar ready · showing exams matching your profile")
        }
    }

    fun skipOnboarding() {
        viewModelScope.launch {
            repository.setOnboardingCompleted(true)
        }
    }

    fun skipLoginPrompt() {
        viewModelScope.launch {
            repository.setLoginPromptSkipped(true)
        }
    }

    fun setPrimaryTargetFamilyId(familyId: String) {
        viewModelScope.launch {
            repository.setPrimaryTargetFamilyId(familyId)
        }
    }

    fun toggleStudiedDomain(domain: ExamSkillDomain) {
        viewModelScope.launch {
            repository.toggleStudiedDomain(domain)
        }
    }

    fun applyExamPresetToStudied(familyId: String) {
        viewModelScope.launch {
            val preset = ExamOverlapEngine.coreDomainsForExam(familyId)
            repository.setStudiedDomains(preset)
        }
    }

    fun clearStudiedDomains() {
        viewModelScope.launch {
            repository.setStudiedDomains(emptySet())
        }
    }

    fun openAiStrategist(request: AiStrategistRequest, forceRefresh: Boolean = false) {
        aiBriefJob?.cancel()
        aiBriefJob = viewModelScope.launch {
            _aiBriefState.value = AiBriefUiState.Loading(request)
            try {
                val profile = studentProfile.value
                val overlaps = ExamOverlapEngine.buildOverlapRadar(
                    targetFamilyId = request.familyId,
                    deadlines = deadlines.value,
                    families = families.value,
                    profile = profile,
                    studiedDomains = studiedDomains.value,
                    limit = 3
                )
                val savedTitles = watches.value.filter { it.active }.map { it.noticeTitle }.distinct()
                val brief = repository.aiStrategist.getOrGenerateBrief(
                    request = request,
                    profile = profile,
                    topOverlaps = overlaps,
                    savedExamTitles = savedTitles,
                    forceRefresh = forceRefresh,
                    onStreamingProgress = { partial ->
                        _aiBriefState.value = AiBriefUiState.Streaming(request, partial.length)
                    }
                )
                _aiBriefState.value = AiBriefUiState.Success(request, brief)
            } catch (e: TimeoutCancellationException) {
                Log.e(VM_AI_TAG, "AI Exam Strategist timed out", e)
                _aiBriefState.value = AiBriefUiState.Error(
                    request = request,
                    message = "AI strategist timed out on the free Spark tier. Please tap Retry in a moment."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_AI_TAG, "AI Exam Strategist failed", e)
                _aiBriefState.value = AiBriefUiState.Error(
                    request = request,
                    message = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Could not generate AI brief right now. Check your connection and retry."
                )
            }
        }
    }

    fun dismissAiStrategist() {
        aiBriefJob?.cancel()
        aiBriefJob = null
        _aiBriefState.value = AiBriefUiState.Idle
    }

    fun openCycleForecastForFamily(
        familyId: String,
        examName: String,
        orgAbbr: String,
        hasActiveNotice: Boolean,
        forceRefresh: Boolean = false
    ) {
        cycleForecastJob?.cancel()
        cycleForecastJob = viewModelScope.launch {
            val req = repository.buildCycleForecastRequest(
                familyId = familyId,
                fallbackExamName = examName,
                fallbackOrgAbbr = orgAbbr,
                hasActiveNotice = hasActiveNotice
            )
            runCycleForecastInternal(req, forceRefresh)
        }
    }

    fun openCycleForecast(
        request: ExamCycleForecastRequest,
        forceRefresh: Boolean = false
    ) {
        cycleForecastJob?.cancel()
        cycleForecastJob = viewModelScope.launch {
            runCycleForecastInternal(request, forceRefresh)
        }
    }

    private suspend fun runCycleForecastInternal(
        request: ExamCycleForecastRequest,
        forceRefresh: Boolean
    ) {
        _cycleForecastState.value = CycleForecastUiState.Loading(request)
        try {
            val forecast = repository.aiCycleForecast.getOrGenerateForecast(
                request = request,
                forceRefresh = forceRefresh,
                onStreamingProgress = { partial ->
                    _cycleForecastState.value = CycleForecastUiState.Streaming(request, partial.length)
                }
            )
            _cycleForecastState.value = CycleForecastUiState.Success(request, forecast)
        } catch (e: TimeoutCancellationException) {
            Log.e(VM_AI_TAG, "AI Cycle Forecast timed out", e)
            _cycleForecastState.value = CycleForecastUiState.Error(
                request = request,
                message = "AI cycle forecast timed out on the free Spark tier. Please tap Retry in a moment."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(VM_AI_TAG, "AI Cycle Forecast failed", e)
            _cycleForecastState.value = CycleForecastUiState.Error(
                request = request,
                message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Could not analyze this exam's notification cycle right now. Check your connection and retry."
            )
        }
    }

    fun dismissCycleForecast() {
        cycleForecastJob?.cancel()
        cycleForecastJob = null
        _cycleForecastState.value = CycleForecastUiState.Idle
    }

    fun saveCycleForecastAlert(
        forecast: ExamCycleForecast,
        daysBefore: Int,
        onSaved: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val cleanId = forecast.familyId.ifBlank {
                "custom:${forecast.examName.lowercase().replace(Regex("[^a-z0-9]+"), "-")}"
            }
            val (_, scheduleLabel) = repository.saveWatch(
                familyId = cleanId,
                noticeId = "forecast_$cleanId",
                noticeTitle = "${forecast.examName} (Expected Release)",
                targetDateIso = forecast.nextExpectedDateIso,
                stageLabel = "Pre-Release Alert · ${forecast.nextExpectedWindow}",
                notifyNew = true,
                daysBefore = daysBefore.coerceIn(1, 90),
                syncToCloudIfSignedIn = _cloudSyncState.value.isSignedIn
            )
            onSaved(scheduleLabel)
            showToast(
                if (scheduleLabel != null) "Pre-notification alert set for $scheduleLabel"
                else "Watching ${forecast.examName} for next release"
            )
        }
    }

    fun toggleSyllabusUnit(unitId: String) {
        viewModelScope.launch {
            repository.toggleSyllabusUnit(unitId)
        }
    }

    fun saveRemoteCatalogUrl(url: String) {
        viewModelScope.launch {
            repository.setRemoteCatalogUrl(url)
            showToast(if (url.isBlank()) "Cleared custom JSON feed URL" else "Static JSON feed saved")
        }
    }

    fun setOperatorMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setOperatorMode(enabled)
        }
    }

    fun toggleNightMode() {
        val next = !isNightMode.value
        viewModelScope.launch {
            repository.setNightMode(next)
        }
    }

    fun openSearch() {
        _isSearchOpen.value = true
    }

    fun closeSearch() {
        _isSearchOpen.value = false
    }

    fun openReminderSheet(request: ReminderSheetRequest) {
        _reminderRequest.value = request
    }

    fun dismissReminderSheet() {
        _reminderRequest.value = null
    }

    fun showToast(message: String) {
        _snackbarMessage.value = message
    }

    fun consumeToast() {
        _snackbarMessage.value = null
    }

    fun saveReminderWatch(
        request: ReminderSheetRequest,
        daysBefore: Int,
        notifyNew: Boolean,
        onSaved: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val (_, scheduleLabel) = repository.saveWatch(
                familyId = request.familyId,
                noticeId = request.noticeId,
                noticeTitle = request.title,
                targetDateIso = request.targetDateIso,
                stageLabel = request.stageLabel,
                notifyNew = notifyNew,
                daysBefore = daysBefore,
                syncToCloudIfSignedIn = _cloudSyncState.value.isSignedIn
            )
            onSaved(scheduleLabel)
            showToast(
                if (scheduleLabel != null) "Reminder set for $scheduleLabel"
                else "Watching ${request.title}"
            )
        }
    }

    fun toggleWatchActive(watch: WatchEntity) {
        viewModelScope.launch {
            repository.toggleWatchActive(watch, _cloudSyncState.value.isSignedIn)
        }
    }

    fun deleteWatch(watchId: String) {
        viewModelScope.launch {
            repository.deleteWatch(watchId, _cloudSyncState.value.isSignedIn)
            showToast("Watch removed")
        }
    }

    fun sendPreviewNotification(watch: WatchEntity) {
        repository.reminderScheduler.sendPreviewNotification(watch)
        showToast("Preview notification fired")
    }

    fun runLiveFeedScan() {
        if (_isScanning.value) return
        lastRemoteSyncAttemptMs = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            _isScanning.value = true
            _scanProgressMessage.value = "Syncing live feed…"
            try {
                val summary = repository.runRemoteFeedSync(
                    onProgress = { status ->
                        _scanProgressMessage.value = status
                    }
                )
                val msg = if (summary.itemsSeen == 0 && summary.itemsNew == 0) {
                    "Feed up to date · no new notices"
                } else {
                    "Feed synced · ${summary.itemsNew} new notices (${summary.itemsSeen} seen)"
                }
                _scanProgressMessage.value = msg
                showToast(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = "Feed sync failed: ${e.localizedMessage ?: "offline"}"
                _scanProgressMessage.value = err
                showToast(err)
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun openAccountSheet() {
        _pendingBookmarkRequest.value = null
        _isAccountSheetOpen.value = true
    }

    fun closeAccountSheet() {
        _isAccountSheetOpen.value = false
        _pendingBookmarkRequest.value = null
    }

    fun toggleBookmark(row: DeadlineRowUi) {
        toggleBookmark(
            ReminderSheetRequest(
                familyId = row.familyId,
                noticeId = row.noticeId,
                title = row.title,
                stageLabel = row.stageLabel,
                targetDateIso = row.eventDateIso,
                initialDaysBefore = row.pickedDaysBefore ?: 7
            )
        )
    }

    fun toggleBookmark(request: ReminderSheetRequest) {
        val existing = watches.value.firstOrNull { w ->
            w.active && if (!request.noticeId.isNullOrBlank()) {
                w.noticeId == request.noticeId
            } else {
                w.noticeId.isNullOrBlank() && w.familyId == request.familyId
            }
        }
        if (existing != null) {
            viewModelScope.launch {
                repository.deleteWatch(existing.id, _cloudSyncState.value.isSignedIn)
                showToast("Removed from Saved & Calendar")
                refreshSignedInUserSheetRow()
            }
            return
        }

        if (_cloudSyncState.value.isSignedIn) {
            viewModelScope.launch {
                repository.saveWatch(
                    familyId = request.familyId,
                    noticeId = request.noticeId,
                    noticeTitle = request.title,
                    targetDateIso = request.targetDateIso,
                    stageLabel = request.stageLabel,
                    notifyNew = true,
                    daysBefore = if (!request.targetDateIso.isNullOrBlank()) request.initialDaysBefore.coerceIn(1, 30) else 0,
                    syncToCloudIfSignedIn = true
                )
                showToast("Bookmarked · visible in Saved & Calendar")
                refreshSignedInUserSheetRow(extraSavedTitle = request.title)
            }
        } else {
            _pendingBookmarkRequest.value = request
            _isAccountSheetOpen.value = true
        }
    }

    fun completePendingBookmarkAsGuest() {
        val req = _pendingBookmarkRequest.value ?: return
        _pendingBookmarkRequest.value = null
        _isAccountSheetOpen.value = false
        viewModelScope.launch {
            repository.saveWatch(
                familyId = req.familyId,
                noticeId = req.noticeId,
                noticeTitle = req.title,
                targetDateIso = req.targetDateIso,
                stageLabel = req.stageLabel,
                notifyNew = true,
                daysBefore = if (!req.targetDateIso.isNullOrBlank()) req.initialDaysBefore.coerceIn(1, 30) else 0,
                syncToCloudIfSignedIn = false
            )
            showToast("Saved on this device · visible in Saved & Calendar")
        }
    }

    private suspend fun refreshSignedInUserSheetRow(extraSavedTitle: String? = null) {
        val user = Firebase.auth.currentUser ?: return
        val email = user.email?.takeIf { it.isNotBlank() } ?: return
        syncUserProfileAndGoogleSheet(
            email = email,
            displayName = user.displayName.orEmpty(),
            photoUrl = user.photoUrl?.toString(),
            profile = studentProfile.value,
            extraSavedTitle = extraSavedTitle
        )
    }

    fun setSigningIn(active: Boolean) {
        _isSigningIn.value = active
    }

    fun setAuthError(message: String?) {
        _cloudSyncState.value = _cloudSyncState.value.copy(lastError = message)
    }

    // --- Cloud Sync (Strictly gated behind signed-in Google user) ---
    fun onUserSignedIn(uid: String, email: String?, displayName: String?, photoUrl: String? = null) {
        val current = _cloudSyncState.value
        if (current.isSignedIn && current.uid == uid && cloudObserverJob?.isActive == true) return

        cloudObserverJob?.cancel()
        _isSigningIn.value = false
        _cloudSyncState.value = CloudSyncUiState(
            isSignedIn = true,
            uid = uid,
            userEmail = email,
            userName = displayName,
            isSyncing = true,
            statusText = "Syncing profile & watches…"
        )

        cloudObserverJob = viewModelScope.launch {
            repository.setLoginPromptSkipped(true)
            // Complete any bookmark the guest tapped right before signing in
            val pendingReq = _pendingBookmarkRequest.value
            if (pendingReq != null) {
                _pendingBookmarkRequest.value = null
                _isAccountSheetOpen.value = false
                repository.saveWatch(
                    familyId = pendingReq.familyId,
                    noticeId = pendingReq.noticeId,
                    noticeTitle = pendingReq.title,
                    targetDateIso = pendingReq.targetDateIso,
                    stageLabel = pendingReq.stageLabel,
                    notifyNew = true,
                    daysBefore = if (!pendingReq.targetDateIso.isNullOrBlank()) pendingReq.initialDaysBefore.coerceIn(1, 30) else 0,
                    syncToCloudIfSignedIn = true
                )
                showToast("Bookmarked ${pendingReq.title} · visible in Saved & Calendar")
            }

            // 1. Record Gmail profile in Firestore /users/{uid} and forward to Owner's Google Sheet
            if (!email.isNullOrBlank()) {
                syncUserProfileAndGoogleSheet(
                    email = email,
                    displayName = displayName.orEmpty(),
                    photoUrl = photoUrl,
                    profile = studentProfile.value,
                    extraSavedTitle = pendingReq?.title,
                    incrementSignIn = true
                )
            }
            if (GoogleSheetLeadSync.isOwnerAdmin(email)) {
                refreshOwnerUsersAndSheetConfig()
            }

            // 2. Push any local-only watches created before sign-in
            val pushRes = repository.pushUnsyncedLocalWatchesToCloud()
            if (pushRes.isFailure) {
                _cloudSyncState.update {
                    it.copy(lastError = pushRes.exceptionOrNull()?.localizedMessage)
                }
            }

            try {
                repository.cloudSync.observeWatches(uid).collect { cloudDocs ->
                    repository.mergeCloudWatchesIntoLocal(cloudDocs)
                    _cloudSyncState.update {
                        it.copy(
                            isSyncing = false,
                            statusText = "Cloud sync active · ${cloudDocs.size} watch${if (cloudDocs.size == 1) "" else "es"} backed up",
                            lastError = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                val firestoreErr = generateSequence<Throwable>(e) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreErr == null) throw e
                _cloudSyncState.update {
                    it.copy(
                        isSyncing = false,
                        statusText = "Cloud sync paused (local reminders still active)",
                        lastError = firestoreErr.localizedMessage
                    )
                }
            } catch (e: Exception) {
                _cloudSyncState.update {
                    it.copy(
                        isSyncing = false,
                        statusText = "Cloud sync paused (local reminders still active)",
                        lastError = e.localizedMessage
                    )
                }
            }
        }
    }

    /**
     * Returns a non-blank Google ID token, refreshing it through Credential Manager when the
     * in-memory token is missing (returning session / process restart) or older than its max age.
     */
    private suspend fun currentGoogleIdToken(forceRefresh: Boolean = false): String? {
        val cached = com.example.data.cloud.lastGoogleIdToken
        if (!forceRefresh && !cached.isNullOrBlank() && !com.example.data.cloud.isRememberedGoogleIdTokenStale()) {
            return cached
        }
        val fresh = runCatching { freshGoogleIdTokenProvider() }.getOrNull()?.takeIf { it.isNotBlank() }
        return fresh ?: cached?.takeIf { it.isNotBlank() }
    }

    private suspend fun syncUserProfileAndGoogleSheet(
        email: String,
        displayName: String,
        photoUrl: String?,
        profile: StudentProfile,
        extraSavedTitle: String? = null,
        incrementSignIn: Boolean = false
    ) {
        val savedRes = repository.cloudSync.upsertUserProfile(
            email = email,
            displayName = displayName,
            photoUrl = photoUrl,
            profile = profile,
            incrementSignIn = incrementSignIn
        )
        val savedDoc = savedRes.getOrNull()
        if (savedDoc == null) {
            val err = savedRes.exceptionOrNull()
            Log.w(VM_AI_TAG, "Could not save Firestore user profile; continuing with Sheet sync", err)
            _cloudSyncState.update {
                it.copy(lastError = err?.localizedMessage ?: "Could not save your profile to the cloud")
            }
        }
        val cfg = repository.cloudSync.getSheetSyncConfig().getOrNull()
        if (cfg != null) {
            _ownerWebhookUrl.value = cfg.webhookUrl
            _ownerSheetEnabled.value = cfg.enabled
        }
        val webhook = cfg?.webhookUrl?.trim().orEmpty()
            .ifBlank { GoogleSheetLeadSync.DEFAULT_WEBHOOK_URL }
        val sheetSyncEnabled = cfg == null || cfg.enabled
        if (!sheetSyncEnabled || !GoogleSheetLeadSync.isValidAppsScriptUrl(webhook)) return

        val idToken = runCatching {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty()
        }.getOrDefault("")
        if (idToken.isBlank()) {
            Log.w(VM_AI_TAG, "Skipping Google Sheet sync: missing Firebase ID token")
            return
        }
        val googleIdToken = currentGoogleIdToken()
        if (googleIdToken.isNullOrBlank()) {
            Log.w(VM_AI_TAG, "Skipping Google Sheet sync: missing Google ID token (no authorized Google account available)")
            return
        }
        val nowIst = "${IstTime.today()} ${IstTime.formatScanTime()}"
        val savedTitles = buildList {
            watches.value.filter { it.active }.forEach { add(it.noticeTitle) }
            if (!extraSavedTitle.isNullOrBlank()) add(extraSavedTitle)
        }.distinct()
        val user = Firebase.auth.currentUser
        val pushRes = GoogleSheetLeadSync.pushUserLoginToSheet(
            webhookUrl = webhook,
            idToken = idToken,
            payload = SheetLoginPayload(
                uid = savedDoc?.uid ?: user?.uid.orEmpty(),
                email = savedDoc?.email ?: email.trim().take(160),
                displayName = savedDoc?.displayName ?: displayName.trim().ifBlank { email.substringBefore('@') },
                qualification = savedDoc?.qualification ?: profile.qualification.label,
                category = savedDoc?.category ?: profile.category.label,
                homeState = savedDoc?.homeState ?: profile.homeStateCode.orEmpty(),
                dobIso = savedDoc?.dobIso ?: profile.dobIso,
                signInCount = savedDoc?.signInCount ?: 1L,
                signedInAtIst = nowIst,
                savedExamsCount = savedTitles.size,
                savedExams = savedTitles.take(10).joinToString(", ")
            ),
            googleIdToken = googleIdToken
        )
        pushRes.onFailure { err ->
            Log.w(VM_AI_TAG, "Google Sheet sync failed: ${err.localizedMessage}", err)
            _cloudSyncState.update {
                it.copy(lastError = "Google Sheet sync failed: ${err.localizedMessage ?: "unknown error"}")
            }
        }
    }

    fun refreshOwnerUsersAndSheetConfig() {
        val email = _cloudSyncState.value.userEmail
        if (!GoogleSheetLeadSync.isOwnerAdmin(email)) return
        viewModelScope.launch {
            _isLoadingOwnerUsers.value = true
            val cfg = repository.cloudSync.getSheetSyncConfig().getOrNull()
            if (cfg != null) {
                _ownerWebhookUrl.value = cfg.webhookUrl
                _ownerSheetEnabled.value = cfg.enabled
            }
            val usersRes = repository.cloudSync.fetchAllRegisteredUsers()
            usersRes.getOrNull()?.let { _registeredUsers.value = it }
            _isLoadingOwnerUsers.value = false
        }
    }

    fun saveAndTestSheetWebhook(rawUrl: String) {
        val email = _cloudSyncState.value.userEmail
        if (!GoogleSheetLeadSync.isOwnerAdmin(email)) return
        val cleanUrl = rawUrl.trim()
        if (!GoogleSheetLeadSync.isValidAppsScriptUrl(cleanUrl)) {
            showToast("URL must start with https://script.google.com/macros/s/ and end with /exec")
            return
        }
        viewModelScope.launch {
            _isTestingSheet.value = true
            val saveRes = repository.cloudSync.saveSheetSyncConfig(cleanUrl, enabled = true)
            if (saveRes.isFailure) {
                _isTestingSheet.value = false
                showToast("Could not save config: ${saveRes.exceptionOrNull()?.localizedMessage ?: "error"}")
                return@launch
            }
            _ownerWebhookUrl.value = cleanUrl
            _ownerSheetEnabled.value = true

            val user = Firebase.auth.currentUser
            val idToken = runCatching { user?.getIdToken(false)?.await()?.token.orEmpty() }.getOrDefault("")
            val googleIdToken = currentGoogleIdToken()
            val profile = studentProfile.value
            val pushRes = GoogleSheetLeadSync.pushUserLoginToSheet(
                webhookUrl = cleanUrl,
                idToken = idToken,
                payload = SheetLoginPayload(
                    uid = user?.uid.orEmpty(),
                    email = user?.email.orEmpty(),
                    displayName = user?.displayName.orEmpty().ifBlank { "JobDedo Owner" },
                    qualification = profile.qualification.label,
                    category = profile.category.label,
                    homeState = profile.homeStateCode.orEmpty(),
                    dobIso = profile.dobIso.orEmpty(),
                    signInCount = 1L,
                    signedInAtIst = "${IstTime.today()} ${IstTime.formatScanTime()}"
                ),
                googleIdToken = googleIdToken
            )
            _isTestingSheet.value = false
            if (pushRes.isSuccess) {
                showToast("Google Sheet connected & test row added!")
            } else {
                showToast("Saved URL, but test failed: ${pushRes.exceptionOrNull()?.localizedMessage ?: "check Apps Script deployment"}")
            }
        }
    }

    fun backfillAllUsersToSheet() {
        val email = _cloudSyncState.value.userEmail
        val webhook = _ownerWebhookUrl.value.trim()
        if (!GoogleSheetLeadSync.isOwnerAdmin(email) || !GoogleSheetLeadSync.isValidAppsScriptUrl(webhook)) return
        viewModelScope.launch {
            _isTestingSheet.value = true
            val idToken = runCatching {
                Firebase.auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty()
            }.getOrDefault("")
            val googleIdToken = currentGoogleIdToken()
            val users = _registeredUsers.value
            var okCount = 0
            for (u in users) {
                val ts = u.lastSignInAt?.toDate()?.let { d ->
                    val z = d.toInstant().atZone(IstTime.ZONE)
                    "${z.toLocalDate()} ${"%02d:%02d".format(z.hour, z.minute)} IST"
                } ?: "${IstTime.today()} ${IstTime.formatScanTime()}"
                val r = GoogleSheetLeadSync.pushUserLoginToSheet(
                    webhookUrl = webhook,
                    idToken = idToken,
                    payload = SheetLoginPayload(
                        uid = u.uid,
                        email = u.email,
                        displayName = u.displayName,
                        qualification = u.qualification,
                        category = u.category,
                        homeState = u.homeState,
                        dobIso = u.dobIso,
                        signInCount = u.signInCount,
                        signedInAtIst = ts
                    ),
                    googleIdToken = googleIdToken
                )
                if (r.isSuccess) okCount++
            }
            _isTestingSheet.value = false
            showToast("Synced $okCount of ${users.size} users to your Google Sheet")
        }
    }

    fun onUserSignedOut() {
        cloudObserverJob?.cancel()
        cloudObserverJob = null
        _isSigningIn.value = false
        _registeredUsers.value = emptyList()
        _ownerWebhookUrl.value = ""
        _ownerSheetEnabled.value = false
        _pendingBookmarkRequest.value = null
        _aiBriefState.value = AiBriefUiState.Idle
        _cycleForecastState.value = CycleForecastUiState.Idle
        _cloudSyncState.value = CloudSyncUiState(
            isSignedIn = false,
            statusText = "Local-only mode · Sign in with Google to back up watches"
        )
    }

    fun deleteCloudAccountAndData(onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _cloudSyncState.update { it.copy(isSyncing = true, lastError = null) }
            val res = repository.cloudSync.deleteUserAccountAndData()
            if (res.isSuccess) {
                com.example.data.cloud.clearRememberedGoogleIdToken()
                onUserSignedOut()
                showToast("Account and cloud data deleted")
                onComplete(true)
            } else {
                val msg = res.exceptionOrNull()?.localizedMessage ?: "Sign in again to delete your account"
                _cloudSyncState.update { it.copy(isSyncing = false, lastError = msg) }
                showToast(msg)
                onComplete(false)
            }
        }
    }

    fun syncCloudNow() {
        if (!_cloudSyncState.value.isSignedIn) return
        viewModelScope.launch {
            _cloudSyncState.update { it.copy(isSyncing = true, lastError = null) }
            val res = repository.pushUnsyncedLocalWatchesToCloud()
            if (res.isSuccess) {
                val pushed = res.getOrDefault(0)
                _cloudSyncState.update {
                    it.copy(
                        isSyncing = false,
                        statusText = "Cloud sync up to date ($pushed new uploaded)"
                    )
                }
                showToast("Watches synced to cloud")
            } else {
                val err = res.exceptionOrNull()?.localizedMessage ?: "Sync error"
                _cloudSyncState.update { it.copy(isSyncing = false, lastError = err) }
                showToast("Cloud sync error: $err")
            }
        }
    }

    // --- Verification Desk Mutations ---
    fun approveNotice(noticeId: String, familyId: String, officialUrl: String) {
        viewModelScope.launch {
            repository.approveNotice(noticeId, familyId, officialUrl)
            showToast("Stamped VERIFIED (official)")
        }
    }

    fun editNoticeDate(dateId: String, newIsoDate: String, newStage: String, newConfidence: String) {
        viewModelScope.launch {
            repository.editNoticeDate(dateId, newIsoDate, newStage, newConfidence)
            showToast("Date updated & logged in revision history")
        }
    }

    fun cancelNotice(noticeId: String) {
        viewModelScope.launch {
            repository.cancelNotice(noticeId)
            showToast("Notice stamped CANCELLED")
        }
    }

    fun rejectNotice(noticeId: String) {
        viewModelScope.launch {
            repository.rejectNotice(noticeId)
            showToast("Notice rejected & removed")
        }
    }

    fun mergeDuplicate(duplicateId: String, targetId: String) {
        viewModelScope.launch {
            repository.mergeDuplicate(duplicateId, targetId)
            showToast("Merged duplicate notice")
        }
    }

    fun addManualOfficialNotice(
        familyId: String,
        title: String,
        kind: String,
        officialUrl: String,
        summary: String,
        stage: String,
        eventDateIso: String
    ) {
        if (title.isBlank()) {
            showToast("Please enter a notice title")
            return
        }
        viewModelScope.launch {
            repository.addManualOfficialNotice(
                familyId = familyId,
                title = title,
                kind = kind,
                officialUrl = officialUrl,
                summary = summary,
                stage = stage,
                eventDateIso = eventDateIso
            )
            showToast("Published verified official notice")
        }
    }

    companion object {
        private const val FOREGROUND_SYNC_DEBOUNCE_MS = 30_000L
        private const val FOREGROUND_PULSE_INTERVAL_MS = 5L * 60L * 1000L
    }
}
