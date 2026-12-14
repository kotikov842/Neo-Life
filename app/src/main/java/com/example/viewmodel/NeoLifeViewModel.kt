package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiDocumentAttachment
import com.example.ai.AiImageAttachment
import com.example.ai.AiModelUnavailableException
import com.example.ai.AttachmentProcessor
import com.example.ai.AutoModelRouter
import com.example.ai.ChatTurnInput
import com.example.ai.GeminiModelCatalog
import com.example.ai.MemoryCommandIntent
import com.example.ai.ModelRoutingDecision
import com.example.ai.NeoAiContextSnapshot
import com.example.ai.NeoAiRepository
import com.example.ai.NeoMemoryEngine
import com.example.ai.ParsedDiaryImport
import com.example.data.AiConversation
import com.example.data.AiStoredMessage
import com.example.data.CalendarEventItem
import com.example.data.ExamItem
import com.example.data.GoalItem
import com.example.data.GradeItem
import com.example.data.HabitItem
import com.example.data.HomeworkAgentMode
import com.example.data.HomeworkItem
import com.example.data.Lesson
import com.example.data.LocalPreferencesStore
import com.example.data.MemoryCategory
import com.example.data.MemoryFact
import com.example.data.MemoryLogItem
import com.example.data.NeoDateUtils
import com.example.data.NeoLifeRepository
import com.example.data.NoteColorTag
import com.example.data.NoteItem
import com.example.data.PendingMemoryProposal
import com.example.data.StudyMode
import com.example.data.TaskItem
import com.example.data.TaskStatus
import com.example.data.UserProfile
import com.example.data.encodeCheckLine
import com.example.data.parseCheckLine
import com.example.notifications.NeoNotificationScheduler
import com.example.school.HonestSchoolPortalConnector
import com.example.school.SchoolPortalConnector
import com.example.school.SchoolScheduleImportParser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "NeoLifeViewModel"

sealed interface DataLoadState<out T> {
    data object Loading : DataLoadState<Nothing>
    data class Success<T>(val data: T) : DataLoadState<T>
    data class Error(val message: String) : DataLoadState<Nothing>
}

sealed interface AiChatUiState {
    data object Idle : AiChatUiState
    data class Loading(val modelName: String, val routingReason: String) : AiChatUiState
    data class Streaming(val partialText: String, val modelName: String, val routingReason: String) : AiChatUiState
    data class Error(val message: String) : AiChatUiState
    data class ModelUnavailable(
        val requestedModelId: String,
        val fallbackModelId: String,
        val message: String
    ) : AiChatUiState
}

sealed interface DiaryImportState {
    data object Idle : DiaryImportState
    data class Parsing(val message: String) : DiaryImportState
    data class Preview(val parsed: ParsedDiaryImport) : DiaryImportState
    data class Error(val message: String) : DiaryImportState
}

class NeoLifeViewModel(
    val userId: String,
    val userEmail: String,
    val initialDisplayName: String,
    val initialPhotoUrl: String,
    private val repository: NeoLifeRepository,
    val aiRepository: NeoAiRepository,
    private val localPrefs: LocalPreferencesStore,
    private val notificationScheduler: NeoNotificationScheduler,
    val schoolPortalConnector: SchoolPortalConnector = HonestSchoolPortalConnector()
) : ViewModel() {

    private fun <T> Flow<T>.toDataLoadState(): StateFlow<DataLoadState<T>> =
        this.map<T, DataLoadState<T>> { DataLoadState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val msg = firestoreError?.localizedMessage
                    ?: error.localizedMessage
                    ?: "Ошибка синхронизации данных"
                emit(DataLoadState.Error(msg))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DataLoadState.Loading)

    val profileState: StateFlow<DataLoadState<UserProfile?>> = repository.observeProfile().toDataLoadState()
    val lessonsState: StateFlow<DataLoadState<List<Lesson>>> = repository.observeLessons().toDataLoadState()
    val homeworkState: StateFlow<DataLoadState<List<HomeworkItem>>> = repository.observeHomework().toDataLoadState()
    val examsState: StateFlow<DataLoadState<List<ExamItem>>> = repository.observeExams().toDataLoadState()
    val gradesState: StateFlow<DataLoadState<List<GradeItem>>> = repository.observeGrades().toDataLoadState()
    val tasksState: StateFlow<DataLoadState<List<TaskItem>>> = repository.observeTasks().toDataLoadState()
    val habitsState: StateFlow<DataLoadState<List<HabitItem>>> = repository.observeHabits().toDataLoadState()
    val notesState: StateFlow<DataLoadState<List<NoteItem>>> = repository.observeNotes().toDataLoadState()
    val goalsState: StateFlow<DataLoadState<List<GoalItem>>> = repository.observeGoals().toDataLoadState()
    val eventsState: StateFlow<DataLoadState<List<CalendarEventItem>>> = repository.observeEvents().toDataLoadState()
    val aiConversationsState: StateFlow<DataLoadState<List<AiConversation>>> = repository.observeAiConversations().toDataLoadState()
    val aiMessagesState: StateFlow<DataLoadState<List<AiStoredMessage>>> = repository.observeAiMessages().toDataLoadState()
    val memoryFactsState: StateFlow<DataLoadState<List<MemoryFact>>> = repository.observeMemoryFacts().toDataLoadState()
    val memoryLogsState: StateFlow<DataLoadState<List<MemoryLogItem>>> = repository.observeMemoryLogs().toDataLoadState()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    // --- NEO AI 3.0 State ---
    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _activeStudyMode = MutableStateFlow(StudyMode.GENERAL)
    val activeStudyMode: StateFlow<StudyMode> = _activeStudyMode.asStateFlow()

    private val _activeHomeworkForAgent = MutableStateFlow<HomeworkItem?>(null)
    val activeHomeworkForAgent: StateFlow<HomeworkItem?> = _activeHomeworkForAgent.asStateFlow()

    private val _activeHomeworkAgentMode = MutableStateFlow(HomeworkAgentMode.STEP_BY_STEP)
    val activeHomeworkAgentMode: StateFlow<HomeworkAgentMode> = _activeHomeworkAgentMode.asStateFlow()

    private val _aiChatState = MutableStateFlow<AiChatUiState>(AiChatUiState.Idle)
    val aiChatState: StateFlow<AiChatUiState> = _aiChatState.asStateFlow()

    private val _lastRoutingDecision = MutableStateFlow<ModelRoutingDecision?>(null)
    val lastRoutingDecision: StateFlow<ModelRoutingDecision?> = _lastRoutingDecision.asStateFlow()

    private val _attachedImages = MutableStateFlow<List<AiImageAttachment>>(emptyList())
    val attachedImages: StateFlow<List<AiImageAttachment>> = _attachedImages.asStateFlow()

    private val _attachedDocuments = MutableStateFlow<List<AiDocumentAttachment>>(emptyList())
    val attachedDocuments: StateFlow<List<AiDocumentAttachment>> = _attachedDocuments.asStateFlow()

    private val _pendingMemoryProposals = MutableStateFlow<List<PendingMemoryProposal>>(emptyList())
    val pendingMemoryProposals: StateFlow<List<PendingMemoryProposal>> = _pendingMemoryProposals.asStateFlow()

    private val _pendingForgetIntent = MutableStateFlow<MemoryCommandIntent.ForgetMatches?>(null)
    val pendingForgetIntent: StateFlow<MemoryCommandIntent.ForgetMatches?> = _pendingForgetIntent.asStateFlow()

    // Sorted messages for currently active conversation (computed off-UI via StateFlow)
    val activeConversationMessages: StateFlow<List<AiStoredMessage>> = combine(
        aiMessagesState,
        activeConversationId
    ) { msgState, convId ->
        val all = (msgState as? DataLoadState.Success)?.data.orEmpty()
        if (convId.isNullOrBlank()) emptyList()
        else all.filter { it.conversationId == convId }.sortedBy { it.clientTimestampMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sortedConversations: StateFlow<List<AiConversation>> = aiConversationsState
        .map { state ->
            (state as? DataLoadState.Success)?.data.orEmpty()
                .sortedByDescending { it.lastActivityMillis }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var activeAiJob: Job? = null
    private var lastSubmittedPrompt: String = ""

    // --- Daily AI Recommendation ---
    private val _dailyRecommendation = MutableStateFlow<String?>(null)
    val dailyRecommendation: StateFlow<String?> = _dailyRecommendation.asStateFlow()
    private val _dailyRecLoading = MutableStateFlow(false)
    val dailyRecLoading: StateFlow<Boolean> = _dailyRecLoading.asStateFlow()
    private val _dailyRecError = MutableStateFlow<String?>(null)
    val dailyRecError: StateFlow<String?> = _dailyRecError.asStateFlow()

    // --- Diary Import State ---
    private val _diaryImportState = MutableStateFlow<DiaryImportState>(DiaryImportState.Idle)
    val diaryImportState: StateFlow<DiaryImportState> = _diaryImportState.asStateFlow()

    init {
        viewModelScope.launch {
            profileState.collect { st ->
                val p = (st as? DataLoadState.Success)?.data
                if (p != null) {
                    _activeStudyMode.value = StudyMode.fromRaw(p.activeStudyMode)
                    localPrefs.saveAppearance(p.themeMode, p.uiDensity)
                    localPrefs.saveAiPrefs(
                        autoModelRouting = p.autoModelRouting,
                        manualModelId = p.manualModelId,
                        memoryEnabled = p.memoryEnabled,
                        activeStudyMode = p.activeStudyMode
                    )
                }
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    private fun currentProfileOrDefault(): UserProfile =
        (profileState.value as? DataLoadState.Success)?.data ?: UserProfile(
            userId = userId,
            displayName = initialDisplayName,
            avatarUri = initialPhotoUrl
        )

    private fun buildContextSnapshot(): NeoAiContextSnapshot = NeoAiContextSnapshot(
        profile = (profileState.value as? DataLoadState.Success)?.data,
        lessons = (lessonsState.value as? DataLoadState.Success)?.data.orEmpty(),
        homework = (homeworkState.value as? DataLoadState.Success)?.data.orEmpty(),
        exams = (examsState.value as? DataLoadState.Success)?.data.orEmpty(),
        grades = (gradesState.value as? DataLoadState.Success)?.data.orEmpty(),
        tasks = (tasksState.value as? DataLoadState.Success)?.data.orEmpty(),
        habits = (habitsState.value as? DataLoadState.Success)?.data.orEmpty(),
        goals = (goalsState.value as? DataLoadState.Success)?.data.orEmpty(),
        events = (eventsState.value as? DataLoadState.Success)?.data.orEmpty(),
        memoryFacts = (memoryFactsState.value as? DataLoadState.Success)?.data.orEmpty()
    )

    // --- PROFILE & ONBOARDING ---
    fun completeOnboarding(
        profile: UserProfile,
        initialLessons: List<Lesson>,
        initialHabits: List<HabitItem>
    ) {
        viewModelScope.launch {
            val saved = repository.saveProfile(profile.copy(onboardingCompleted = true))
            if (saved.isFailure) {
                _snackbarMessage.value = "Не удалось сохранить профиль. Проверьте интернет."
                return@launch
            }
            localPrefs.saveAppearance(profile.themeMode, profile.uiDensity)
            initialLessons.forEach { if (it.subject.isNotBlank()) repository.saveLesson(it) }
            initialHabits.forEach { if (it.title.isNotBlank()) repository.saveHabit(it) }
            _snackbarMessage.value = "Добро пожаловать в NEO LIFE 3.0!"
        }
    }

    fun saveProfile(profile: UserProfile, feedback: String? = "Настройки сохранены") {
        viewModelScope.launch {
            val res = repository.saveProfile(profile)
            if (res.isSuccess) {
                localPrefs.saveAppearance(profile.themeMode, profile.uiDensity)
                localPrefs.saveAiPrefs(
                    autoModelRouting = profile.autoModelRouting,
                    manualModelId = profile.manualModelId,
                    memoryEnabled = profile.memoryEnabled,
                    activeStudyMode = profile.activeStudyMode
                )
                if (feedback != null) _snackbarMessage.value = feedback
            } else {
                _snackbarMessage.value = "Ошибка сохранения настроек"
            }
        }
    }

    fun reopenOnboarding() {
        val current = currentProfileOrDefault()
        saveProfile(current.copy(onboardingCompleted = false), feedback = null)
    }

    // --- MODEL SETTINGS & STUDY MODE ---
    fun selectStudyMode(mode: StudyMode) {
        _activeStudyMode.value = mode
        if (mode != StudyMode.HOMEWORK) {
            _activeHomeworkForAgent.value = null
        }
        val profile = currentProfileOrDefault()
        if (profile.activeStudyMode != mode.name) {
            saveProfile(profile.copy(activeStudyMode = mode.name), feedback = null)
        }
    }

    fun updateAiModelSettings(
        autoRouting: Boolean,
        manualModelId: String,
        defaultModelId: String,
        complexModelId: String,
        homeworkModelId: String,
        visionModelId: String
    ) {
        val profile = currentProfileOrDefault()
        saveProfile(
            profile.copy(
                autoModelRouting = autoRouting,
                manualModelId = manualModelId,
                defaultModelId = defaultModelId,
                complexModelId = complexModelId,
                homeworkModelId = homeworkModelId,
                visionModelId = visionModelId
            ),
            feedback = if (autoRouting) "Включён автовыбор моделей Gemini"
            else "Выбрана модель: ${GeminiModelCatalog.findById(manualModelId).displayName}"
        )
    }

    fun switchToAvailableFallbackModel(fallbackModelId: String) {
        val profile = currentProfileOrDefault()
        saveProfile(
            profile.copy(
                autoModelRouting = false,
                manualModelId = fallbackModelId,
                complexModelId = fallbackModelId
            ),
            feedback = "Переключено на ${GeminiModelCatalog.findById(fallbackModelId).displayName}"
        )
        _aiChatState.value = AiChatUiState.Idle
    }

    // --- CONVERSATIONS ---
    fun startNewAiConversation(
        studyMode: StudyMode = _activeStudyMode.value,
        linkedHomework: HomeworkItem? = null
    ) {
        activeAiJob?.cancel()
        _activeConversationId.value = null
        _activeStudyMode.value = studyMode
        _activeHomeworkForAgent.value = linkedHomework
        _aiChatState.value = AiChatUiState.Idle
        _attachedImages.value = emptyList()
        _attachedDocuments.value = emptyList()
    }

    fun selectAiConversation(conversation: AiConversation) {
        activeAiJob?.cancel()
        _activeConversationId.value = conversation.id
        _activeStudyMode.value = StudyMode.fromRaw(conversation.studyMode)
        val hwList = (homeworkState.value as? DataLoadState.Success)?.data.orEmpty()
        _activeHomeworkForAgent.value = if (conversation.linkedHomeworkId.isNotBlank()) {
            hwList.firstOrNull { it.id == conversation.linkedHomeworkId }
        } else null
        _aiChatState.value = AiChatUiState.Idle
    }

    fun deleteAiConversation(conversationId: String) {
        viewModelScope.launch {
            val allMsgs = (aiMessagesState.value as? DataLoadState.Success)?.data.orEmpty()
            val ids = allMsgs.filter { it.conversationId == conversationId }.map { it.id }
            val res = repository.deleteAiConversationWithMessages(conversationId, ids)
            if (res.isSuccess) {
                if (_activeConversationId.value == conversationId) {
                    _activeConversationId.value = null
                }
                _snackbarMessage.value = "Диалог удалён"
            } else {
                _snackbarMessage.value = "Не удалось удалить диалог"
            }
        }
    }

    fun clearActiveAiChat() {
        val currentId = _activeConversationId.value
        if (currentId != null) {
            deleteAiConversation(currentId)
        } else {
            startNewAiConversation()
        }
    }

    // --- ATTACHMENTS (ZERO-PERMISSION PHOTO PICKER & SAF) ---
    fun attachImages(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val current = _attachedImages.value.toMutableList()
            var added = 0
            for (uri in uris) {
                if (current.size >= 4) break
                val res = AttachmentProcessor.loadImageAttachment(context, uri)
                if (res.isSuccess) {
                    current.add(res.getOrThrow())
                    added++
                }
            }
            _attachedImages.value = current
            if (added > 0) {
                _snackbarMessage.value = "Прикреплено фото: $added"
            } else {
                _snackbarMessage.value = "Не удалось загрузить выбранное фото"
            }
        }
    }

    fun attachDocument(context: Context, uri: Uri) {
        viewModelScope.launch {
            if (_attachedDocuments.value.size >= 3) {
                _snackbarMessage.value = "Можно прикрепить до 3 документов одновременно"
                return@launch
            }
            val res = AttachmentProcessor.loadDocumentAttachment(context, uri)
            if (res.isSuccess) {
                _attachedDocuments.value = _attachedDocuments.value + res.getOrThrow()
                _snackbarMessage.value = "Документ прикреплён: ${res.getOrThrow().displayName}"
            } else {
                _snackbarMessage.value = res.exceptionOrNull()?.message ?: "Не удалось прочитать документ"
            }
        }
    }

    fun removeImageAttachment(id: String) {
        _attachedImages.value = _attachedImages.value.filterNot { it.id == id }
    }

    fun removeDocumentAttachment(id: String) {
        _attachedDocuments.value = _attachedDocuments.value.filterNot { it.id == id }
    }

    // --- HOMEWORK AGENT ---
    fun openHomeworkAgent(homework: HomeworkItem, mode: HomeworkAgentMode = HomeworkAgentMode.STEP_BY_STEP) {
        _activeHomeworkForAgent.value = homework
        _activeHomeworkAgentMode.value = mode
        _activeStudyMode.value = StudyMode.HOMEWORK
        // Reuse existing conversation linked to this homework if present
        val existing = sortedConversations.value.firstOrNull { it.linkedHomeworkId == homework.id }
        _activeConversationId.value = existing?.id
        _aiChatState.value = AiChatUiState.Idle
    }

    fun setHomeworkAgentMode(mode: HomeworkAgentMode) {
        _activeHomeworkAgentMode.value = mode
    }

    fun saveAiAnswerToNotes(
        title: String,
        content: String,
        linkedHomework: HomeworkItem? = _activeHomeworkForAgent.value
    ) {
        val note = NoteItem(
            title = title.trim().ifBlank {
                linkedHomework?.let { "Решение ДЗ: ${it.subject}" } ?: "Ответ NEO AI"
            }.take(160),
            content = content.trim().take(12000),
            category = if (linkedHomework != null) "Школа" else "NEO AI",
            colorTag = if (linkedHomework != null) NoteColorTag.CYAN.name else NoteColorTag.EMERALD.name,
            linkedHomeworkId = linkedHomework?.id.orEmpty(),
            linkedSubject = linkedHomework?.subject.orEmpty()
        )
        saveNote(note, customFeedback = "Сохранено в Заметки")
    }

    // --- SEND & STREAM NEO AI MESSAGE ---
    fun sendAiMessage(
        rawText: String,
        overrideHomeworkMode: HomeworkAgentMode? = null
    ) {
        val trimmed = rawText.trim()
        val imagesSnapshot = _attachedImages.value
        val docsSnapshot = _attachedDocuments.value
        if (trimmed.isEmpty() && imagesSnapshot.isEmpty() && docsSnapshot.isEmpty()) return

        activeAiJob?.cancel()
        lastSubmittedPrompt = trimmed

        val profile = currentProfileOrDefault()
        val studyMode = _activeStudyMode.value
        val linkedHw = _activeHomeworkForAgent.value
        val homeworkMode = overrideHomeworkMode
            ?: if (linkedHw != null || studyMode == StudyMode.HOMEWORK) _activeHomeworkAgentMode.value else null

        val routing = AutoModelRouter.resolveModel(
            profile = profile,
            userPrompt = trimmed,
            studyMode = studyMode,
            hasImages = imagesSnapshot.isNotEmpty(),
            hasDocuments = docsSnapshot.isNotEmpty(),
            isHomeworkAgent = linkedHw != null
        )
        _lastRoutingDecision.value = routing

        val existingMemory = (memoryFactsState.value as? DataLoadState.Success)?.data.orEmpty()
        if (profile.memoryEnabled && trimmed.isNotEmpty()) {
            when (val cmd = NeoMemoryEngine.detectDirectCommand(trimmed, existingMemory)) {
                is MemoryCommandIntent.RememberProposal -> {
                    _pendingMemoryProposals.value = (_pendingMemoryProposals.value + cmd.proposal).takeLast(4)
                }
                is MemoryCommandIntent.ForgetMatches -> {
                    if (cmd.matchingFacts.isNotEmpty()) {
                        _pendingForgetIntent.value = cmd
                    }
                }
                null -> Unit
            }
        }

        val attachmentSummary = buildList {
            if (imagesSnapshot.isNotEmpty()) add("Фото: ${imagesSnapshot.size}")
            docsSnapshot.forEach { add(it.displayName) }
        }.joinToString(" • ").take(280)

        val displayUserText = trimmed.ifBlank {
            when {
                imagesSnapshot.isNotEmpty() -> "Проанализируй прикреплённые фото"
                docsSnapshot.isNotEmpty() -> "Разбери прикреплённый документ"
                else -> "Запрос"
            }
        }

        // Clear input attachments immediately after capturing snapshot
        _attachedImages.value = emptyList()
        _attachedDocuments.value = emptyList()

        activeAiJob = viewModelScope.launch {
            _aiChatState.value = AiChatUiState.Loading(routing.model.displayName, routing.reasonRu)

            val historyTurns = activeConversationMessages.value.map {
                ChatTurnInput(
                    role = if (it.role == "assistant") "model" else "user",
                    text = it.text
                )
            }

            // Ensure conversation exists in Firestore
            val convId = ensureConversationCreated(
                firstMessage = displayUserText,
                studyMode = studyMode,
                linkedHomework = linkedHw,
                modelId = routing.model.id
            )
            if (convId == null) {
                _aiChatState.value = AiChatUiState.Error("Не удалось создать диалог. Проверьте интернет.")
                return@launch
            }

            val now = System.currentTimeMillis()
            repository.saveAiMessage(
                AiStoredMessage(
                    conversationId = convId,
                    role = "user",
                    text = displayUserText,
                    modelId = routing.model.id,
                    studyMode = studyMode.name,
                    attachmentSummary = attachmentSummary,
                    clientTimestampMillis = now
                )
            )

            var lastPartial = ""
            try {
                val result = aiRepository.streamChatReply(
                    routingDecision = routing,
                    studyMode = studyMode,
                    homeworkMode = homeworkMode,
                    linkedHomework = linkedHw,
                    history = historyTurns,
                    userMessage = displayUserText,
                    images = imagesSnapshot,
                    documents = docsSnapshot,
                    contextSnapshot = buildContextSnapshot(),
                    onPartialUpdate = { partial ->
                        lastPartial = partial
                        _aiChatState.value = AiChatUiState.Streaming(
                            partialText = partial,
                            modelName = routing.model.displayName,
                            routingReason = routing.reasonRu
                        )
                    }
                )

                val actualModel = GeminiModelCatalog.findById(result.actualModelId)
                repository.saveAiMessage(
                    AiStoredMessage(
                        conversationId = convId,
                        role = "assistant",
                        text = result.text,
                        modelId = result.actualModelId,
                        studyMode = studyMode.name,
                        attachmentSummary = "",
                        clientTimestampMillis = System.currentTimeMillis()
                    )
                )

                updateConversationMetadata(
                    convId = convId,
                    preview = result.text.take(140),
                    modelId = result.actualModelId,
                    studyMode = studyMode
                )

                _aiChatState.value = AiChatUiState.Idle
                if (result.usedFallback) {
                    _snackbarMessage.value = "Использована резервная модель: ${actualModel.displayName}"
                }

                // Background NEO Memory proposal extraction (NEVER auto-saves without confirmation!)
                if (profile.memoryEnabled && trimmed.length >= 16) {
                    launch {
                        val candidates = aiRepository.extractMemoryCandidates(
                            userMessage = trimmed,
                            assistantReply = result.text,
                            existingFacts = (memoryFactsState.value as? DataLoadState.Success)?.data.orEmpty()
                        )
                        if (candidates.isNotEmpty()) {
                            val existingPending = _pendingMemoryProposals.value
                            val merged = (existingPending + candidates)
                                .distinctBy { it.content.lowercase() }
                                .takeLast(4)
                            _pendingMemoryProposals.value = merged
                        }
                    }
                }
            } catch (e: CancellationException) {
                // User tapped "Stop Generation" — persist partial text if substantial
                if (lastPartial.isNotBlank()) {
                    viewModelScope.launch {
                        repository.saveAiMessage(
                            AiStoredMessage(
                                conversationId = convId,
                                role = "assistant",
                                text = "$lastPartial\n\n[Генерация остановлена пользователем]",
                                modelId = routing.model.id,
                                studyMode = studyMode.name,
                                attachmentSummary = "",
                                clientTimestampMillis = System.currentTimeMillis()
                            )
                        )
                    }
                }
                _aiChatState.value = AiChatUiState.Idle
                throw e
            } catch (e: AiModelUnavailableException) {
                Log.w(TAG, "Model unavailable: ${e.requestedModelId}", e)
                _aiChatState.value = AiChatUiState.ModelUnavailable(
                    requestedModelId = e.requestedModelId,
                    fallbackModelId = e.suggestedFallbackModelId,
                    message = e.message ?: "Выбранная модель недоступна."
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "NEO AI timeout", e)
                _aiChatState.value = AiChatUiState.Error("Превышено время ожидания ответа Gemini. Повторите запрос или выберите более быструю модель.")
            } catch (e: Exception) {
                Log.e(TAG, "NEO AI error", e)
                _aiChatState.value = AiChatUiState.Error(
                    e.localizedMessage ?: "Не удалось получить ответ от NEO AI."
                )
            }
        }
    }

    fun stopAiGeneration() {
        activeAiJob?.cancel()
        activeAiJob = null
        _aiChatState.value = AiChatUiState.Idle
    }

    fun regenerateLastResponse() {
        val msgs = activeConversationMessages.value
        val lastUser = msgs.lastOrNull { it.role == "user" }?.text ?: lastSubmittedPrompt
        if (lastUser.isNotBlank()) {
            sendAiMessage(lastUser)
        }
    }

    private suspend fun ensureConversationCreated(
        firstMessage: String,
        studyMode: StudyMode,
        linkedHomework: HomeworkItem?,
        modelId: String
    ): String? {
        val currentId = _activeConversationId.value
        if (!currentId.isNullOrBlank()) return currentId

        val title = when {
            linkedHomework != null -> "ДЗ: ${linkedHomework.subject} — ${linkedHomework.title.take(40)}"
            else -> firstMessage.replace("\n", " ").trim().take(54).ifBlank { "Новый диалог" }
        }
        val res = repository.createOrUpdateAiConversation(
            AiConversation(
                title = title,
                studyMode = studyMode.name,
                linkedHomeworkId = linkedHomework?.id.orEmpty(),
                lastModelId = modelId,
                preview = firstMessage.take(140),
                messageCount = 1,
                lastActivityMillis = System.currentTimeMillis()
            )
        )
        return res.getOrNull()?.also { _activeConversationId.value = it }
    }

    private suspend fun updateConversationMetadata(
        convId: String,
        preview: String,
        modelId: String,
        studyMode: StudyMode
    ) {
        val existing = sortedConversations.value.firstOrNull { it.id == convId }
        repository.createOrUpdateAiConversation(
            AiConversation(
                id = convId,
                title = existing?.title ?: "Диалог NEO AI",
                studyMode = studyMode.name,
                linkedHomeworkId = existing?.linkedHomeworkId.orEmpty(),
                lastModelId = modelId,
                preview = preview.replace("\n", " ").trim().take(180),
                messageCount = (existing?.messageCount ?: 0) + 2,
                lastActivityMillis = System.currentTimeMillis()
            )
        )
    }

    // --- NEO MEMORY MANAGEMENT (EXPLICIT CONFIRMATION) ---
    fun approveMemoryProposal(
        proposal: PendingMemoryProposal,
        editedContent: String = proposal.content,
        editedCategory: MemoryCategory = proposal.category
    ) {
        val clean = editedContent.trim()
        if (clean.length < 2) return
        if (NeoMemoryEngine.containsSensitiveSecret(clean)) {
            _snackbarMessage.value = "NEO Memory не сохраняет пароли, ключи и секретные данные"
            dismissMemoryProposal(proposal.id)
            return
        }
        viewModelScope.launch {
            val res = repository.saveMemoryFact(
                MemoryFact(
                    category = editedCategory.name,
                    content = clean,
                    source = proposal.source
                )
            )
            dismissMemoryProposal(proposal.id)
            _snackbarMessage.value = if (res.isSuccess) "Сохранено в NEO Memory" else "Не удалось сохранить факт"
        }
    }

    fun dismissMemoryProposal(proposalId: String) {
        _pendingMemoryProposals.value = _pendingMemoryProposals.value.filterNot { it.id == proposalId }
    }

    fun confirmForgetMemories(facts: List<MemoryFact>) {
        viewModelScope.launch {
            facts.forEach { repository.deleteMemoryFact(it) }
            _pendingForgetIntent.value = null
            _snackbarMessage.value = "Удалено из NEO Memory: ${facts.size}"
        }
    }

    fun dismissForgetIntent() {
        _pendingForgetIntent.value = null
    }

    fun saveMemoryFact(fact: MemoryFact) {
        if (NeoMemoryEngine.containsSensitiveSecret(fact.content)) {
            _snackbarMessage.value = "Секреты, пароли и токены не сохраняются в NEO Memory"
            return
        }
        viewModelScope.launch {
            val res = repository.saveMemoryFact(fact)
            _snackbarMessage.value = if (res.isSuccess) "Память обновлена" else "Не удалось сохранить факт"
        }
    }

    fun deleteMemoryFact(fact: MemoryFact) {
        viewModelScope.launch {
            val res = repository.deleteMemoryFact(fact)
            _snackbarMessage.value = if (res.isSuccess) "Факт удалён из памяти" else "Ошибка удаления"
        }
    }

    fun clearAllMemoryFacts() {
        viewModelScope.launch {
            val all = (memoryFactsState.value as? DataLoadState.Success)?.data.orEmpty()
            val res = repository.clearAllMemoryFacts(all)
            _pendingMemoryProposals.value = emptyList()
            _snackbarMessage.value = if (res.isSuccess) "NEO Memory полностью очищена" else "Не удалось очистить память"
        }
    }

    // --- DAILY AI RECOMMENDATION ---
    fun refreshDailyAiRecommendation() {
        viewModelScope.launch {
            _dailyRecLoading.value = true
            _dailyRecError.value = null
            try {
                val rec = aiRepository.generateDailyRecommendation(buildContextSnapshot())
                _dailyRecommendation.value = rec
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Daily rec error", e)
                _dailyRecError.value = e.localizedMessage ?: "Не удалось обновить рекомендацию NEO AI"
            } finally {
                _dailyRecLoading.value = false
            }
        }
    }

    // --- DIARY IMPORT ("МОЯ ШКОЛА. ДНЕВНИК") ---
    fun parseDiaryScreenshots(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _diaryImportState.value = DiaryImportState.Parsing("Распознаём скриншоты дневника через NEO AI Vision...")
            try {
                val bitmaps = uris.take(3).mapNotNull { uri ->
                    AttachmentProcessor.loadImageAttachment(context, uri).getOrNull()?.bitmap
                }
                if (bitmaps.isEmpty()) {
                    _diaryImportState.value = DiaryImportState.Error("Не удалось прочитать выбранные изображения.")
                    return@launch
                }
                val parsed = aiRepository.parseDiaryScreenshots(bitmaps)
                if (parsed.lessons.isEmpty() && parsed.homework.isEmpty()) {
                    _diaryImportState.value = DiaryImportState.Error("На скриншотах не найдено расписания или домашних заданий. Попробуйте более чёткий скриншот.")
                } else {
                    _diaryImportState.value = DiaryImportState.Preview(parsed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Diary screenshot parse failed", e)
                _diaryImportState.value = DiaryImportState.Error(
                    e.localizedMessage ?: "Ошибка распознавания скриншотов дневника"
                )
            }
        }
    }

    fun parseDiaryFile(fileName: String, content: String) {
        viewModelScope.launch {
            _diaryImportState.value = DiaryImportState.Parsing("Разбираем файл $fileName...")
            val parsedResult = withContext(Dispatchers.Default) {
                SchoolScheduleImportParser.parseFile(fileName, content)
            }
            parsedResult.onSuccess { parsed ->
                if (parsed.lessons.isEmpty() && parsed.homework.isEmpty()) {
                    _diaryImportState.value = DiaryImportState.Error("В файле не найдено записей расписания или ДЗ.")
                } else {
                    _diaryImportState.value = DiaryImportState.Preview(parsed)
                }
            }.onFailure { err ->
                _diaryImportState.value = DiaryImportState.Error(err.message ?: "Не удалось разобрать файл")
            }
        }
    }

    fun commitDiaryImport(lessons: List<Lesson>, homework: List<HomeworkItem>) {
        viewModelScope.launch {
            var count = 0
            lessons.forEach { if (repository.saveLesson(it).isSuccess) count++ }
            homework.forEach { if (repository.saveHomework(it).isSuccess) count++ }
            _diaryImportState.value = DiaryImportState.Idle
            _snackbarMessage.value = "Импортировано в Школу: $count записей"
        }
    }

    fun dismissDiaryImport() {
        _diaryImportState.value = DiaryImportState.Idle
    }

    // --- SCHOOL CRUD ---
    fun saveLesson(lesson: Lesson) {
        viewModelScope.launch {
            val res = repository.saveLesson(lesson)
            _snackbarMessage.value = if (res.isSuccess) "Урок сохранён" else "Ошибка сохранения урока"
        }
    }

    fun deleteLesson(id: String) {
        viewModelScope.launch {
            val res = repository.deleteLesson(id)
            _snackbarMessage.value = if (res.isSuccess) "Урок удалён" else "Ошибка удаления урока"
        }
    }

    fun saveHomework(hw: HomeworkItem) {
        viewModelScope.launch {
            val res = repository.saveHomework(hw)
            if (res.isSuccess) {
                val lead = currentProfileOrDefault().reminderLeadMinutes
                if (hw.reminderEnabled && !hw.completed && hw.dueEpochMillis > 0L) {
                    notificationScheduler.scheduleReminder(
                        id = ("hw_" + hw.title + hw.dueEpochMillis).hashCode(),
                        title = "Домашнее задание: ${hw.subject}",
                        message = hw.title,
                        triggerAtMillis = hw.dueEpochMillis - lead * 60_000L
                    )
                }
                _snackbarMessage.value = "Домашнее задание сохранено"
            } else {
                _snackbarMessage.value = "Ошибка сохранения ДЗ"
            }
        }
    }

    fun toggleHomework(hw: HomeworkItem) {
        viewModelScope.launch {
            val res = repository.toggleHomework(hw.id, !hw.completed)
            if (res.isFailure) _snackbarMessage.value = "Не удалось обновить статус ДЗ"
        }
    }

    fun markHomeworkCompleted(hw: HomeworkItem) {
        viewModelScope.launch {
            val res = repository.toggleHomework(hw.id, true)
            _snackbarMessage.value = if (res.isSuccess) "ДЗ «${hw.title}» отмечено выполненным" else "Ошибка обновления ДЗ"
        }
    }

    fun deleteHomework(id: String) {
        viewModelScope.launch {
            val res = repository.deleteHomework(id)
            _snackbarMessage.value = if (res.isSuccess) "ДЗ удалено" else "Ошибка удаления ДЗ"
        }
    }

    fun saveExam(exam: ExamItem) {
        viewModelScope.launch {
            val res = repository.saveExam(exam)
            if (res.isSuccess) {
                val lead = currentProfileOrDefault().reminderLeadMinutes
                if (exam.reminderEnabled && !exam.prepCompleted && exam.dateEpochMillis > 0L) {
                    notificationScheduler.scheduleReminder(
                        id = ("exam_" + exam.title + exam.dateEpochMillis).hashCode(),
                        title = "Контрольная: ${exam.subject}",
                        message = exam.title,
                        triggerAtMillis = exam.dateEpochMillis - maxOf(lead, 60) * 60_000L
                    )
                }
                _snackbarMessage.value = "Контрольная сохранена"
            } else {
                _snackbarMessage.value = "Ошибка сохранения контрольной"
            }
        }
    }

    fun toggleExamPrep(exam: ExamItem) {
        viewModelScope.launch {
            val res = repository.toggleExamPrep(exam.id, !exam.prepCompleted)
            if (res.isFailure) _snackbarMessage.value = "Ошибка обновления статуса"
        }
    }

    fun deleteExam(id: String) {
        viewModelScope.launch {
            val res = repository.deleteExam(id)
            _snackbarMessage.value = if (res.isSuccess) "Контрольная удалена" else "Ошибка удаления"
        }
    }

    fun saveGrade(grade: GradeItem) {
        viewModelScope.launch {
            val res = repository.saveGrade(grade)
            _snackbarMessage.value = if (res.isSuccess) "Оценка добавлена" else "Ошибка сохранения оценки"
        }
    }

    fun deleteGrade(id: String) {
        viewModelScope.launch {
            val res = repository.deleteGrade(id)
            _snackbarMessage.value = if (res.isSuccess) "Оценка удалена" else "Ошибка удаления оценки"
        }
    }

    // --- TASKS, HABITS, NOTES, GOALS, EVENTS ---
    fun saveTask(task: TaskItem) {
        viewModelScope.launch {
            val res = repository.saveTask(task)
            if (res.isSuccess) {
                val lead = currentProfileOrDefault().reminderLeadMinutes
                if (task.reminderEnabled && task.status != TaskStatus.DONE.name && task.dueEpochMillis > 0L) {
                    notificationScheduler.scheduleReminder(
                        id = ("task_" + task.title + task.dueEpochMillis).hashCode(),
                        title = "Задача NEO LIFE",
                        message = task.title,
                        triggerAtMillis = task.dueEpochMillis - lead * 60_000L
                    )
                }
                _snackbarMessage.value = "Задача сохранена"
            } else {
                _snackbarMessage.value = "Ошибка сохранения задачи"
            }
        }
    }

    fun cycleTaskStatus(task: TaskItem) {
        val next = when (TaskStatus.fromRaw(task.status)) {
            TaskStatus.TODO -> TaskStatus.IN_PROGRESS
            TaskStatus.IN_PROGRESS -> TaskStatus.DONE
            TaskStatus.DONE -> TaskStatus.TODO
        }
        viewModelScope.launch {
            val res = repository.updateTaskStatus(task.id, next)
            if (res.isFailure) _snackbarMessage.value = "Ошибка обновления статуса"
        }
    }

    fun deleteTask(id: String) {
        viewModelScope.launch {
            val res = repository.deleteTask(id)
            _snackbarMessage.value = if (res.isSuccess) "Задача удалена" else "Ошибка удаления задачи"
        }
    }

    fun saveHabit(habit: HabitItem) {
        viewModelScope.launch {
            val res = repository.saveHabit(habit)
            _snackbarMessage.value = if (res.isSuccess) "Привычка сохранена" else "Ошибка сохранения привычки"
        }
    }

    fun toggleHabitForDate(habit: HabitItem, dateKey: String = NeoDateUtils.todayKey()) {
        viewModelScope.launch {
            val res = repository.toggleHabitDate(habit, dateKey)
            if (res.isFailure) _snackbarMessage.value = "Не удалось отметить привычку"
        }
    }

    fun deleteHabit(id: String) {
        viewModelScope.launch {
            val res = repository.deleteHabit(id)
            _snackbarMessage.value = if (res.isSuccess) "Привычка удалена" else "Ошибка удаления привычки"
        }
    }

    fun saveNote(note: NoteItem, customFeedback: String = "Заметка сохранена") {
        viewModelScope.launch {
            val res = repository.saveNote(note)
            _snackbarMessage.value = if (res.isSuccess) customFeedback else "Ошибка сохранения заметки"
        }
    }

    fun toggleNotePin(note: NoteItem) {
        viewModelScope.launch {
            val res = repository.toggleNotePinned(note.id, !note.pinned)
            if (res.isFailure) _snackbarMessage.value = "Не удалось закрепить заметку"
        }
    }

    fun toggleNoteChecklistLine(note: NoteItem, index: Int) {
        if (index !in note.checklistLines.indices) return
        val updated = note.checklistLines.toMutableList()
        val parsed = parseCheckLine(updated[index])
        updated[index] = encodeCheckLine(!parsed.checked, parsed.text)
        viewModelScope.launch {
            repository.updateNoteChecklist(note.id, updated)
        }
    }

    fun deleteNote(id: String) {
        viewModelScope.launch {
            val res = repository.deleteNote(id)
            _snackbarMessage.value = if (res.isSuccess) "Заметка удалена" else "Ошибка удаления заметки"
        }
    }

    fun saveGoal(goal: GoalItem) {
        viewModelScope.launch {
            val res = repository.saveGoal(goal)
            _snackbarMessage.value = if (res.isSuccess) "Цель сохранена" else "Ошибка сохранения цели"
        }
    }

    fun toggleGoalMilestone(goal: GoalItem, index: Int) {
        if (index !in goal.milestoneLines.indices) return
        val updated = goal.milestoneLines.toMutableList()
        val parsed = parseCheckLine(updated[index])
        updated[index] = encodeCheckLine(!parsed.checked, parsed.text)
        viewModelScope.launch {
            repository.updateGoalMilestones(goal.id, updated)
        }
    }

    fun deleteGoal(id: String) {
        viewModelScope.launch {
            val res = repository.deleteGoal(id)
            _snackbarMessage.value = if (res.isSuccess) "Цель удалена" else "Ошибка удаления цели"
        }
    }

    fun saveEvent(event: CalendarEventItem) {
        viewModelScope.launch {
            val res = repository.saveEvent(event)
            if (res.isSuccess) {
                val lead = currentProfileOrDefault().reminderLeadMinutes
                if (event.reminderEnabled && event.startEpochMillis > 0L) {
                    notificationScheduler.scheduleReminder(
                        id = ("ev_" + event.title + event.startEpochMillis).hashCode(),
                        title = "Событие: ${event.title}",
                        message = event.description.ifBlank { NeoDateUtils.formatDateTimeRu(event.startEpochMillis) },
                        triggerAtMillis = event.startEpochMillis - lead * 60_000L
                    )
                }
                _snackbarMessage.value = "Событие сохранено"
            } else {
                _snackbarMessage.value = "Ошибка сохранения события"
            }
        }
    }

    fun deleteEvent(id: String) {
        viewModelScope.launch {
            val res = repository.deleteEvent(id)
            _snackbarMessage.value = if (res.isSuccess) "Событие удалено" else "Ошибка удаления события"
        }
    }

    // --- BACKUP JSON ---
    fun buildBackupJson(): String {
        val s = buildContextSnapshot()
        val notes = (notesState.value as? DataLoadState.Success)?.data.orEmpty()
        return repository.buildBackupJson(
            profile = s.profile,
            lessons = s.lessons,
            homework = s.homework,
            exams = s.exams,
            grades = s.grades,
            tasks = s.tasks,
            habits = s.habits,
            notes = notes,
            goals = s.goals,
            events = s.events,
            memoryFacts = s.memoryFacts
        )
    }

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            val res = repository.importBackupJson(json)
            if (res.isSuccess) {
                _snackbarMessage.value = "Импортировано записей: ${res.getOrDefault(0)}"
            } else {
                _snackbarMessage.value = "Ошибка импорта JSON: проверьте формат файла"
            }
        }
    }
}
