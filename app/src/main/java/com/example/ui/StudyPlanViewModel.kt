package com.example.ui

import android.graphics.Bitmap
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BUILT_IN_CALCULUS_ID
import com.example.data.CalculusCurriculum
import com.example.data.ConfidenceLevel
import com.example.data.CurriculumSection
import com.example.data.CustomTopicDoc
import com.example.data.ErrorLogDoc
import com.example.data.StudyPlanRepository
import com.example.data.StudySubject
import com.example.data.SubjectGeneratorService
import com.example.data.TopicProgressDoc
import com.example.data.UiState
import com.example.ui.theme.AccentBlue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppDestination(val route: String) {
    DASHBOARD("dashboard"),
    MIND_MAP("mind_map"),
    ERROR_LOG("error_log")
}

enum class StatusFilter(val label: String) {
    ALL("All Status"),
    REMAINING("Remaining"),
    COMPLETED("Completed"),
    MASTERED("Mastered"),
    PRACTICING("Practicing")
}

sealed interface SubjectCreationState {
    data object Idle : SubjectCreationState
    data object Generating : SubjectCreationState
    data class Error(val message: String) : SubjectCreationState
}

data class TopicItemUi(
    val id: String,
    val docId: String,
    val sectionId: String,
    val sectionTitle: String,
    val title: String,
    val completed: Boolean,
    val confidence: ConfidenceLevel,
    val note: String,
    val isCustom: Boolean
)

data class StudyStats(
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val masteredCount: Int = 0,
    val practicingCount: Int = 0,
    val openErrorCount: Int = 0
) {
    val progressFraction: Float
        get() = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount.toFloat()
    val progressPercent: Int
        get() = (progressFraction * 100f).toInt()
}

data class TimerUiState(
    val presetMinutes: Int = 25,
    val modeLabel: String = "Focus",
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false
) {
    val formattedTime: String
        get() {
            val m = remainingSeconds / 60
            val s = remainingSeconds % 60
            return "%02d:%02d".format(m, s)
        }
}

data class ActiveNoteTarget(
    val subjectId: String,
    val docId: String,
    val isCustom: Boolean,
    val sectionTitle: String,
    val topicTitle: String,
    val initialNote: String
)

data class StudyDashboardData(
    val subject: StudySubject,
    val sections: List<CurriculumSection> = emptyList(),
    val availableTags: List<String> = listOf("All"),
    val errorChapters: List<String> = emptyList(),
    val progressMap: Map<String, TopicProgressDoc> = emptyMap(),
    val customTopics: List<CustomTopicDoc> = emptyList(),
    val errorLogs: List<ErrorLogDoc> = emptyList(),
    val stats: StudyStats = StudyStats(),
    val sectionItems: Map<String, List<TopicItemUi>> = emptyMap()
)

val BUILT_IN_CALCULUS_SUBJECT = StudySubject(
    id = BUILT_IN_CALCULUS_ID,
    name = "Calculus",
    subtitle = "Ch. 1–6",
    accentColor = AccentBlue,
    isBuiltIn = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudyPlanViewModel(
    private val repository: StudyPlanRepository,
    private val generatorService: SubjectGeneratorService = SubjectGeneratorService()
) : ViewModel() {

    private val _activeSubjectId = MutableStateFlow(BUILT_IN_CALCULUS_ID)
    val activeSubjectId: StateFlow<String> = _activeSubjectId.asStateFlow()

    val subjects: StateFlow<List<StudySubject>> = repository.observeCustomSubjects()
        .map { custom -> listOf(BUILT_IN_CALCULUS_SUBJECT) + custom }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(listOf(BUILT_IN_CALCULUS_SUBJECT))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = listOf(BUILT_IN_CALCULUS_SUBJECT)
        )

    private val _subjectCreationState = MutableStateFlow<SubjectCreationState>(SubjectCreationState.Idle)
    val subjectCreationState: StateFlow<SubjectCreationState> = _subjectCreationState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _statusFilter = MutableStateFlow(StatusFilter.ALL)
    val statusFilter: StateFlow<StatusFilter> = _statusFilter.asStateFlow()

    private val _tagFilter = MutableStateFlow("All")
    val tagFilter: StateFlow<String> = _tagFilter.asStateFlow()

    private val _collapsedSections = MutableStateFlow<Set<String>>(emptySet())
    val collapsedSections: StateFlow<Set<String>> = _collapsedSections.asStateFlow()

    private val _mmCollapsedSections = MutableStateFlow<Set<String>>(emptySet())
    val mmCollapsedSections: StateFlow<Set<String>> = _mmCollapsedSections.asStateFlow()

    private val _timerState = MutableStateFlow(TimerUiState())
    val timerState: StateFlow<TimerUiState> = _timerState.asStateFlow()

    private val _activeNote = MutableStateFlow<ActiveNoteTarget?>(null)
    val activeNote: StateFlow<ActiveNoteTarget?> = _activeNote.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private var timerJob: Job? = null

    val dashboardState: StateFlow<UiState<StudyDashboardData>> = combine(
        _activeSubjectId,
        subjects
    ) { activeId, list ->
        val resolved = list.firstOrNull { it.id == activeId } ?: BUILT_IN_CALCULUS_SUBJECT
        resolved
    }.flatMapLatest { activeSubject ->
        combine(
            repository.observeSections(activeSubject.id),
            repository.observeTopicProgress(activeSubject.id),
            repository.observeCustomTopics(activeSubject.id),
            repository.observeErrorLogs(activeSubject.id)
        ) { sections, progressMap, customTopics, errorLogs ->
            buildDashboardData(activeSubject, sections, progressMap, customTopics, errorLogs)
        }
            .map<StudyDashboardData, UiState<StudyDashboardData>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to sync study plan data."))
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    private fun buildDashboardData(
        subject: StudySubject,
        sections: List<CurriculumSection>,
        progressMap: Map<String, TopicProgressDoc>,
        customTopics: List<CustomTopicDoc>,
        errorLogs: List<ErrorLogDoc>
    ): StudyDashboardData {
        val customBySection = customTopics.groupBy { it.sectionId }
        val sectionItems = linkedMapOf<String, List<TopicItemUi>>()

        var total = 0
        var completed = 0
        var mastered = 0
        var practicing = 0

        sections.forEach { section ->
            val builtIn = section.topics.map { topic ->
                val stateDoc = progressMap[topic.firestoreDocId]
                val isDone = stateDoc?.completed == true
                val conf = ConfidenceLevel.fromRaw(stateDoc?.confidence)
                total++
                if (isDone) completed++
                if (conf == ConfidenceLevel.MASTERED) mastered++
                if (conf == ConfidenceLevel.PRACTICING) practicing++
                TopicItemUi(
                    id = topic.id,
                    docId = topic.firestoreDocId,
                    sectionId = section.id,
                    sectionTitle = section.title,
                    title = topic.title,
                    completed = isDone,
                    confidence = conf,
                    note = stateDoc?.note.orEmpty(),
                    isCustom = false
                )
            }
            val custom = customBySection[section.id].orEmpty().map { doc ->
                val isDone = doc.completed
                val conf = ConfidenceLevel.fromRaw(doc.confidence)
                total++
                if (isDone) completed++
                if (conf == ConfidenceLevel.MASTERED) mastered++
                if (conf == ConfidenceLevel.PRACTICING) practicing++
                TopicItemUi(
                    id = doc.id,
                    docId = doc.id,
                    sectionId = section.id,
                    sectionTitle = section.title,
                    title = doc.title,
                    completed = isDone,
                    confidence = conf,
                    note = doc.note.orEmpty(),
                    isCustom = true
                )
            }
            sectionItems[section.id] = builtIn + custom
        }

        val tags = listOf("All") + sections.map { it.tag }.distinct()
        val chapters = if (subject.isBuiltIn) {
            CalculusCurriculum.errorChapters
        } else {
            sections.map { it.title }.ifEmpty { listOf("General") }
        }

        return StudyDashboardData(
            subject = subject,
            sections = sections,
            availableTags = tags,
            errorChapters = chapters,
            progressMap = progressMap,
            customTopics = customTopics,
            errorLogs = errorLogs,
            stats = StudyStats(
                completedCount = completed,
                totalCount = total,
                masteredCount = mastered,
                practicingCount = practicing,
                openErrorCount = errorLogs.count { !it.resolved }
            ),
            sectionItems = sectionItems
        )
    }

    // Subject Switching & Creation
    fun selectSubject(subjectId: String) {
        if (_activeSubjectId.value != subjectId) {
            _activeSubjectId.value = subjectId
            _tagFilter.value = "All"
            _searchQuery.value = ""
            _statusFilter.value = StatusFilter.ALL
            _collapsedSections.value = emptySet()
            _mmCollapsedSections.value = emptySet()
        }
    }

    fun clearSubjectCreationError() {
        if (_subjectCreationState.value is SubjectCreationState.Error) {
            _subjectCreationState.value = SubjectCreationState.Idle
        }
    }

    fun generateAndSaveSubject(
        subjectHint: String,
        subtitleHint: String,
        outlineText: String,
        imageBitmap: Bitmap?,
        onCreated: () -> Unit
    ) {
        if (_subjectCreationState.value is SubjectCreationState.Generating) return
        _subjectCreationState.value = SubjectCreationState.Generating

        viewModelScope.launch {
            val genResult = generatorService.generateSubjectPlan(
                subjectHint = subjectHint,
                subtitleHint = subtitleHint,
                outlineText = outlineText,
                imageBitmap = imageBitmap
            )
            genResult.onSuccess { plan ->
                val saveResult = repository.createSubjectWithSections(plan)
                saveResult.onSuccess { newSubjectId ->
                    _subjectCreationState.value = SubjectCreationState.Idle
                    selectSubject(newSubjectId)
                    onCreated()
                    _toastEvents.tryEmit("Created ${plan.name} (${plan.sections.size} sections)")
                }.onFailure { err ->
                    _subjectCreationState.value = SubjectCreationState.Error(
                        err.localizedMessage ?: "Generated plan, but failed to save to database."
                    )
                }
            }.onFailure { err ->
                _subjectCreationState.value = SubjectCreationState.Error(
                    err.localizedMessage ?: "Could not generate study plan. Please try again."
                )
            }
        }
    }

    fun deleteSubject(subject: StudySubject) {
        if (subject.isBuiltIn) return
        viewModelScope.launch {
            repository.deleteSubject(subject.id)
                .onSuccess {
                    if (_activeSubjectId.value == subject.id) {
                        selectSubject(BUILT_IN_CALCULUS_ID)
                    }
                    _toastEvents.tryEmit("Deleted ${subject.name}")
                }
                .onFailure {
                    _toastEvents.tryEmit("Failed to delete ${subject.name}")
                }
        }
    }

    // Filters & Collapse
    fun updateSearchQuery(query: String) { _searchQuery.value = query }
    fun updateStatusFilter(filter: StatusFilter) { _statusFilter.value = filter }
    fun updateTagFilter(tag: String) { _tagFilter.value = tag }

    fun toggleSectionCollapsed(sectionId: String) {
        _collapsedSections.update { current ->
            if (sectionId in current) current - sectionId else current + sectionId
        }
    }

    fun expandAllSections(expand: Boolean) {
        val currentIds = (dashboardState.value as? UiState.Success)?.data?.sections?.map { it.id }?.toSet().orEmpty()
        _collapsedSections.value = if (expand) emptySet() else currentIds
    }

    fun toggleMindMapBranch(sectionId: String) {
        _mmCollapsedSections.update { current ->
            if (sectionId in current) current - sectionId else current + sectionId
        }
    }

    fun toggleAllMindMapBranches() {
        val allIds = (dashboardState.value as? UiState.Success)?.data?.sections?.map { it.id }?.toSet().orEmpty()
        _mmCollapsedSections.update { current ->
            val anyExpanded = allIds.any { it !in current }
            if (anyExpanded) allIds else emptySet()
        }
    }

    // Topic Actions
    fun toggleTopicCompleted(item: TopicItemUi) {
        val subjectId = _activeSubjectId.value
        val nextDone = !item.completed
        val nextConf = if (nextDone && item.confidence == ConfidenceLevel.NONE) {
            ConfidenceLevel.MASTERED
        } else {
            item.confidence
        }
        viewModelScope.launch {
            val result = if (item.isCustom) {
                repository.updateCustomTopic(subjectId, item.docId, completed = nextDone, confidence = nextConf)
            } else {
                repository.upsertTopicProgress(subjectId, item.docId, completed = nextDone, confidence = nextConf)
            }
            result.onFailure {
                _toastEvents.tryEmit("Couldn't save progress. Check connection.")
            }
        }
    }

    fun cycleTopicConfidence(item: TopicItemUi) {
        val subjectId = _activeSubjectId.value
        val nextConf = item.confidence.next()
        val nextDone = if (nextConf == ConfidenceLevel.MASTERED) true else item.completed
        viewModelScope.launch {
            val result = if (item.isCustom) {
                repository.updateCustomTopic(subjectId, item.docId, completed = nextDone, confidence = nextConf)
            } else {
                repository.upsertTopicProgress(subjectId, item.docId, completed = nextDone, confidence = nextConf)
            }
            result.onFailure {
                _toastEvents.tryEmit("Couldn't update confidence.")
            }
        }
    }

    fun openNoteModal(item: TopicItemUi) {
        _activeNote.value = ActiveNoteTarget(
            subjectId = _activeSubjectId.value,
            docId = item.docId,
            isCustom = item.isCustom,
            sectionTitle = item.sectionTitle,
            topicTitle = item.title,
            initialNote = item.note
        )
    }

    fun closeNoteModal() { _activeNote.value = null }

    fun saveTopicNote(noteText: String) {
        val target = _activeNote.value ?: return
        _activeNote.value = null
        viewModelScope.launch {
            val result = if (target.isCustom) {
                repository.updateCustomTopic(target.subjectId, target.docId, note = noteText, updateNote = true)
            } else {
                repository.upsertTopicProgress(target.subjectId, target.docId, note = noteText, updateNote = true)
            }
            result.onSuccess {
                _toastEvents.tryEmit("Note saved")
            }.onFailure {
                _toastEvents.tryEmit("Failed to save note")
            }
        }
    }

    fun addCustomTopic(sectionId: String, title: String) {
        if (title.isBlank()) return
        val subjectId = _activeSubjectId.value
        viewModelScope.launch {
            repository.addCustomTopic(subjectId, sectionId, title)
                .onSuccess { _toastEvents.tryEmit("Custom topic added") }
                .onFailure { _toastEvents.tryEmit("Couldn't add custom topic") }
        }
    }

    fun deleteCustomTopic(topicId: String) {
        val subjectId = _activeSubjectId.value
        viewModelScope.launch {
            repository.deleteCustomTopic(subjectId, topicId)
                .onSuccess { _toastEvents.tryEmit("Custom topic removed") }
                .onFailure { _toastEvents.tryEmit("Couldn't delete topic") }
        }
    }

    // Error Logs
    fun addErrorLog(
        chapter: String,
        problem: String,
        mistakeType: String,
        dueDate: String,
        notes: String,
        onSuccess: () -> Unit
    ) {
        if (problem.isBlank()) {
            _toastEvents.tryEmit("Enter a problem number or reference")
            return
        }
        val subjectId = _activeSubjectId.value
        viewModelScope.launch {
            repository.addErrorLog(subjectId, chapter, problem, mistakeType, dueDate, notes)
                .onSuccess {
                    onSuccess()
                    _toastEvents.tryEmit("Added to Error Log")
                }
                .onFailure {
                    _toastEvents.tryEmit("Couldn't log problem")
                }
        }
    }

    fun toggleErrorResolved(log: ErrorLogDoc) {
        val subjectId = _activeSubjectId.value
        viewModelScope.launch {
            repository.toggleErrorResolved(subjectId, log.id, !log.resolved)
                .onFailure { _toastEvents.tryEmit("Couldn't update error entry") }
        }
    }

    fun deleteErrorLog(logId: String) {
        val subjectId = _activeSubjectId.value
        viewModelScope.launch {
            repository.deleteErrorLog(subjectId, logId)
                .onSuccess { _toastEvents.tryEmit("Entry removed") }
                .onFailure { _toastEvents.tryEmit("Couldn't remove entry") }
        }
    }

    // Reset & Export
    fun resetAllProgress() {
        val current = (dashboardState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.resetAllProgress(
                subjectId = current.subject.id,
                progressIds = current.progressMap.keys.toList(),
                customTopicIds = current.customTopics.map { it.id }
            ).onSuccess {
                _toastEvents.tryEmit("Progress reset for ${current.subject.name}")
            }.onFailure {
                _toastEvents.tryEmit("Failed to reset progress")
            }
        }
    }

    fun buildExportJson(): String? {
        val current = (dashboardState.value as? UiState.Success)?.data ?: return null
        return repository.buildExportJson(
            subject = current.subject,
            sections = current.sections,
            topicProgress = current.progressMap,
            customTopics = current.customTopics,
            errorLogs = current.errorLogs
        )
    }

    fun emitToast(message: String) { _toastEvents.tryEmit(message) }

    // Focus Timer
    fun selectTimerPreset(minutes: Int) {
        timerJob?.cancel()
        val label = CalculusCurriculum.timerPresets
            .firstOrNull { it.minutes == minutes }?.modeLabel ?: "Focus"
        _timerState.value = TimerUiState(
            presetMinutes = minutes,
            modeLabel = label,
            remainingSeconds = minutes * 60,
            isRunning = false
        )
    }

    fun toggleTimer() {
        val cur = _timerState.value
        if (cur.isRunning) {
            timerJob?.cancel()
            _timerState.update { it.copy(isRunning = false) }
        } else {
            val startFrom = if (cur.remainingSeconds <= 0) cur.presetMinutes * 60 else cur.remainingSeconds
            _timerState.update { it.copy(remainingSeconds = startFrom, isRunning = true) }
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                while (_timerState.value.remainingSeconds > 0 && _timerState.value.isRunning) {
                    delay(1000L)
                    _timerState.update { state ->
                        if (!state.isRunning) state
                        else state.copy(remainingSeconds = (state.remainingSeconds - 1).coerceAtLeast(0))
                    }
                }
                if (_timerState.value.remainingSeconds == 0 && _timerState.value.isRunning) {
                    _timerState.update { it.copy(isRunning = false) }
                    playCompletionChime()
                    _toastEvents.tryEmit("Timer complete! Take a quick breather.")
                }
            }
        }
    }

    fun resetTimer() {
        timerJob?.cancel()
        _timerState.update {
            it.copy(remainingSeconds = it.presetMinutes * 60, isRunning = false)
        }
    }

    private fun playCompletionChime() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 300)
        } catch (_: Exception) {
            // Audio unavailable
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }
}
