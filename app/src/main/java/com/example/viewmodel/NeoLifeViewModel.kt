package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.NeoAiRepository
import com.example.ai.NeoChatMessage
import com.example.ai.NeoContextSnapshot
import com.example.data.AiStyle
import com.example.data.CalendarEventItem
import com.example.data.GoalItem
import com.example.data.GradeItem
import com.example.data.HabitItem
import com.example.data.HomeworkItem
import com.example.data.Lesson
import com.example.data.LocalPreferencesStore
import com.example.data.NeoDateUtils
import com.example.data.NeoLifeRepository
import com.example.data.NoteItem
import com.example.data.TaskItem
import com.example.data.TaskStatus
import com.example.data.UserProfile
import com.example.notifications.NeoNotificationScheduler
import com.example.school.DisconnectedSchoolPortalConnector
import com.example.school.SchoolPortalConnector
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "NeoLifeViewModel"

sealed interface DataLoadState<out T> {
    data object Loading : DataLoadState<Nothing>
    data class Success<T>(val data: T) : DataLoadState<T>
    data class Error(val message: String) : DataLoadState<Nothing>
}

sealed interface AiChatUiState {
    data object Idle : AiChatUiState
    data object Loading : AiChatUiState
    data class Streaming(val partialText: String) : AiChatUiState
    data class Error(val message: String) : AiChatUiState
}

class NeoLifeViewModel(
    val userId: String,
    val userEmail: String,
    val initialDisplayName: String,
    val initialPhotoUrl: String,
    private val repository: NeoLifeRepository,
    private val aiRepository: NeoAiRepository,
    private val localPrefs: LocalPreferencesStore,
    private val notificationScheduler: NeoNotificationScheduler,
    val schoolPortalConnector: SchoolPortalConnector = DisconnectedSchoolPortalConnector()
) : ViewModel() {

    private fun <T> Flow<T>.toSafeUiState(defaultError: String): StateFlow<DataLoadState<T>> =
        this.map<T, DataLoadState<T>> { DataLoadState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(DataLoadState.Error(root.localizedMessage ?: defaultError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataLoadState.Loading
            )

    val profileState: StateFlow<DataLoadState<UserProfile?>> =
        repository.observeProfile().toSafeUiState("Не удалось загрузить профиль")

    val lessonsState: StateFlow<DataLoadState<List<Lesson>>> =
        repository.observeLessons().toSafeUiState("Не удалось загрузить расписание")

    val homeworkState: StateFlow<DataLoadState<List<HomeworkItem>>> =
        repository.observeHomework().toSafeUiState("Не удалось загрузить ДЗ")

    val gradesState: StateFlow<DataLoadState<List<GradeItem>>> =
        repository.observeGrades().toSafeUiState("Не удалось загрузить оценки")

    val tasksState: StateFlow<DataLoadState<List<TaskItem>>> =
        repository.observeTasks().toSafeUiState("Не удалось загрузить задачи")

    val habitsState: StateFlow<DataLoadState<List<HabitItem>>> =
        repository.observeHabits().toSafeUiState("Не удалось загрузить привычки")

    val notesState: StateFlow<DataLoadState<List<NoteItem>>> =
        repository.observeNotes().toSafeUiState("Не удалось загрузить заметки")

    val goalsState: StateFlow<DataLoadState<List<GoalItem>>> =
        repository.observeGoals().toSafeUiState("Не удалось загрузить цели")

    val eventsState: StateFlow<DataLoadState<List<CalendarEventItem>>> =
        repository.observeEvents().toSafeUiState("Не удалось загрузить события")

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<NeoChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<NeoChatMessage>> = _chatMessages.asStateFlow()

    private val _aiChatState = MutableStateFlow<AiChatUiState>(AiChatUiState.Idle)
    val aiChatState: StateFlow<AiChatUiState> = _aiChatState.asStateFlow()

    private val _dailyRecommendation = MutableStateFlow<String?>(null)
    val dailyRecommendation: StateFlow<String?> = _dailyRecommendation.asStateFlow()

    private val _dailyRecLoading = MutableStateFlow(false)
    val dailyRecLoading: StateFlow<Boolean> = _dailyRecLoading.asStateFlow()

    private val _dailyRecError = MutableStateFlow<String?>(null)
    val dailyRecError: StateFlow<String?> = _dailyRecError.asStateFlow()

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    private fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun currentProfileOrDefault(): UserProfile {
        val loaded = (profileState.value as? DataLoadState.Success)?.data
        return loaded ?: UserProfile(
            userId = userId,
            displayName = initialDisplayName,
            avatarUri = initialPhotoUrl
        )
    }

    private fun currentLessons() = (lessonsState.value as? DataLoadState.Success)?.data.orEmpty()
    private fun currentHomework() = (homeworkState.value as? DataLoadState.Success)?.data.orEmpty()
    private fun currentGrades() = (gradesState.value as? DataLoadState.Success)?.data.orEmpty()
    private fun currentTasks() = (tasksState.value as? DataLoadState.Success)?.data.orEmpty()
    private fun currentHabits() = (habitsState.value as? DataLoadState.Success)?.data.orEmpty()
    private fun currentNotes() = (notesState.value as? DataLoadState.Success)?.data.orEmpty()
    private fun currentGoals() = (goalsState.value as? DataLoadState.Success)?.data.orEmpty()
    private fun currentEvents() = (eventsState.value as? DataLoadState.Success)?.data.orEmpty()

    private fun syncNotifications() {
        notificationScheduler.syncReminders(
            profile = (profileState.value as? DataLoadState.Success)?.data,
            lessons = currentLessons(),
            homework = currentHomework(),
            tasks = currentTasks(),
            habits = currentHabits(),
            events = currentEvents()
        )
    }

    fun saveProfile(profile: UserProfile, feedback: String? = "Профиль обновлён") {
        viewModelScope.launch {
            localPrefs.saveAppearance(profile.themeMode, profile.uiDensity)
            repository.saveProfile(profile.copy(userId = userId))
                .onSuccess {
                    syncNotifications()
                    if (feedback != null) showMessage(feedback)
                }
                .onFailure { showMessage("Ошибка сохранения профиля: ${it.localizedMessage ?: "повторите позже"}") }
        }
    }

    fun completeOnboarding(
        profile: UserProfile,
        initialLessons: List<Lesson>,
        initialHabits: List<HabitItem>
    ) {
        viewModelScope.launch {
            localPrefs.saveAppearance(profile.themeMode, profile.uiDensity)
            val saved = repository.saveProfile(profile.copy(userId = userId, onboardingCompleted = true))
            if (saved.isFailure) {
                showMessage("Не удалось сохранить профиль: ${saved.exceptionOrNull()?.localizedMessage}")
                return@launch
            }
            initialLessons.forEach { repository.saveLesson(it) }
            initialHabits.forEach { repository.saveHabit(it) }
            syncNotifications()
            showMessage("Добро пожаловать в NEO LIFE!")
        }
    }

    fun reopenOnboarding() {
        val current = currentProfileOrDefault()
        saveProfile(current.copy(onboardingCompleted = false), feedback = null)
    }

    // --- SCHOOL CRUD ---
    fun saveLesson(lesson: Lesson) {
        if (lesson.subject.isBlank()) {
            showMessage("Укажите название предмета")
            return
        }
        viewModelScope.launch {
            repository.saveLesson(lesson)
                .onSuccess {
                    syncNotifications()
                    showMessage(if (lesson.id.isBlank()) "Урок добавлен" else "Урок обновлён")
                }
                .onFailure { showMessage("Ошибка сохранения урока: ${it.localizedMessage}") }
        }
    }

    fun deleteLesson(id: String) {
        viewModelScope.launch {
            repository.deleteLesson(id)
                .onSuccess { showMessage("Урок удалён") }
                .onFailure { showMessage("Ошибка удаления: ${it.localizedMessage}") }
        }
    }

    fun saveHomework(hw: HomeworkItem) {
        if (hw.subject.isBlank() || hw.title.isBlank()) {
            showMessage("Укажите предмет и задание")
            return
        }
        viewModelScope.launch {
            repository.saveHomework(hw)
                .onSuccess {
                    syncNotifications()
                    showMessage(if (hw.id.isBlank()) "ДЗ добавлено" else "ДЗ обновлено")
                }
                .onFailure { showMessage("Ошибка сохранения ДЗ: ${it.localizedMessage}") }
        }
    }

    fun toggleHomework(hw: HomeworkItem) {
        viewModelScope.launch {
            repository.toggleHomework(hw.id, !hw.completed)
                .onFailure { showMessage("Ошибка обновления ДЗ") }
        }
    }

    fun deleteHomework(id: String) {
        viewModelScope.launch {
            repository.deleteHomework(id)
                .onSuccess { showMessage("Домашнее задание удалено") }
                .onFailure { showMessage("Ошибка удаления ДЗ") }
        }
    }

    fun saveGrade(grade: GradeItem) {
        if (grade.subject.isBlank()) {
            showMessage("Укажите предмет")
            return
        }
        viewModelScope.launch {
            repository.saveGrade(grade)
                .onSuccess { showMessage("Оценка сохранена") }
                .onFailure { showMessage("Ошибка сохранения оценки: ${it.localizedMessage}") }
        }
    }

    fun deleteGrade(id: String) {
        viewModelScope.launch {
            repository.deleteGrade(id)
                .onSuccess { showMessage("Оценка удалена") }
                .onFailure { showMessage("Ошибка удаления оценки") }
        }
    }

    // --- TASKS CRUD ---
    fun saveTask(task: TaskItem) {
        if (task.title.isBlank()) {
            showMessage("Введите название задачи")
            return
        }
        viewModelScope.launch {
            repository.saveTask(task)
                .onSuccess {
                    syncNotifications()
                    showMessage(if (task.id.isBlank()) "Задача создана" else "Задача обновлена")
                }
                .onFailure { showMessage("Ошибка сохранения задачи: ${it.localizedMessage}") }
        }
    }

    fun cycleTaskStatus(task: TaskItem) {
        val next = when (TaskStatus.fromRaw(task.status)) {
            TaskStatus.TODO -> TaskStatus.DONE
            TaskStatus.IN_PROGRESS -> TaskStatus.DONE
            TaskStatus.DONE -> TaskStatus.TODO
        }
        viewModelScope.launch {
            repository.updateTaskStatus(task.id, next)
                .onFailure { showMessage("Ошибка обновления статуса") }
        }
    }

    fun setTaskStatus(task: TaskItem, status: TaskStatus) {
        viewModelScope.launch {
            repository.updateTaskStatus(task.id, status)
                .onFailure { showMessage("Ошибка обновления статуса") }
        }
    }

    fun deleteTask(id: String) {
        viewModelScope.launch {
            repository.deleteTask(id)
                .onSuccess { showMessage("Задача удалена") }
                .onFailure { showMessage("Ошибка удаления задачи") }
        }
    }

    // --- HABITS CRUD ---
    fun saveHabit(habit: HabitItem) {
        if (habit.title.isBlank()) {
            showMessage("Введите название привычки")
            return
        }
        viewModelScope.launch {
            repository.saveHabit(habit)
                .onSuccess {
                    syncNotifications()
                    showMessage(if (habit.id.isBlank()) "Привычка создана" else "Привычка обновлена")
                }
                .onFailure { showMessage("Ошибка сохранения привычки: ${it.localizedMessage}") }
        }
    }

    fun toggleHabitForDate(habit: HabitItem, dateKey: String = NeoDateUtils.todayKey()) {
        viewModelScope.launch {
            repository.toggleHabitDate(habit, dateKey)
                .onFailure { showMessage("Не удалось обновить отметку привычки") }
        }
    }

    fun deleteHabit(id: String) {
        viewModelScope.launch {
            repository.deleteHabit(id)
                .onSuccess { showMessage("Привычка удалена") }
                .onFailure { showMessage("Ошибка удаления привычки") }
        }
    }

    // --- NOTES CRUD ---
    fun saveNote(note: NoteItem) {
        if (note.title.isBlank() && note.content.isBlank() && note.checklistLines.isEmpty()) {
            showMessage("Заполните заголовок, текст или чек-лист")
            return
        }
        viewModelScope.launch {
            repository.saveNote(note)
                .onSuccess { showMessage(if (note.id.isBlank()) "Заметка создана" else "Заметка обновлена") }
                .onFailure { showMessage("Ошибка сохранения заметки: ${it.localizedMessage}") }
        }
    }

    fun toggleNotePin(note: NoteItem) {
        viewModelScope.launch {
            repository.toggleNotePinned(note.id, !note.pinned)
                .onFailure { showMessage("Не удалось закрепить заметку") }
        }
    }

    fun toggleNoteChecklistLine(note: NoteItem, index: Int) {
        if (index !in note.checklistLines.indices) return
        val updated = note.checklistLines.toMutableList()
        val line = updated[index]
        updated[index] = if (line.startsWith("1|")) "0|" + line.drop(2) else "1|" + line.removePrefix("0|")
        viewModelScope.launch {
            repository.updateNoteChecklist(note.id, updated)
                .onFailure { showMessage("Ошибка обновления чек-листа") }
        }
    }

    fun deleteNote(id: String) {
        viewModelScope.launch {
            repository.deleteNote(id)
                .onSuccess { showMessage("Заметка удалена") }
                .onFailure { showMessage("Ошибка удаления заметки") }
        }
    }

    // --- GOALS CRUD ---
    fun saveGoal(goal: GoalItem) {
        if (goal.title.isBlank()) {
            showMessage("Введите название цели")
            return
        }
        viewModelScope.launch {
            repository.saveGoal(goal)
                .onSuccess { showMessage(if (goal.id.isBlank()) "Цель создана" else "Цель обновлена") }
                .onFailure { showMessage("Ошибка сохранения цели: ${it.localizedMessage}") }
        }
    }

    fun toggleGoalMilestone(goal: GoalItem, index: Int) {
        if (index !in goal.milestoneLines.indices) return
        val updated = goal.milestoneLines.toMutableList()
        val line = updated[index]
        updated[index] = if (line.startsWith("1|")) "0|" + line.drop(2) else "1|" + line.removePrefix("0|")
        viewModelScope.launch {
            repository.updateGoalMilestones(goal.id, updated)
                .onFailure { showMessage("Ошибка обновления этапа цели") }
        }
    }

    fun deleteGoal(id: String) {
        viewModelScope.launch {
            repository.deleteGoal(id)
                .onSuccess { showMessage("Цель удалена") }
                .onFailure { showMessage("Ошибка удаления цели") }
        }
    }

    // --- CALENDAR EVENTS CRUD ---
    fun saveEvent(event: CalendarEventItem) {
        if (event.title.isBlank()) {
            showMessage("Введите название события")
            return
        }
        viewModelScope.launch {
            repository.saveEvent(event)
                .onSuccess {
                    syncNotifications()
                    showMessage(if (event.id.isBlank()) "Событие добавлено" else "Событие обновлено")
                }
                .onFailure { showMessage("Ошибка сохранения события: ${it.localizedMessage}") }
        }
    }

    fun deleteEvent(id: String) {
        viewModelScope.launch {
            repository.deleteEvent(id)
                .onSuccess { showMessage("Событие удалено") }
                .onFailure { showMessage("Ошибка удаления события") }
        }
    }

    // --- BACKUP JSON ---
    fun buildBackupJson(): String = repository.buildBackupJson(
        profile = (profileState.value as? DataLoadState.Success)?.data,
        lessons = currentLessons(),
        homework = currentHomework(),
        grades = currentGrades(),
        tasks = currentTasks(),
        habits = currentHabits(),
        notes = currentNotes(),
        goals = currentGoals(),
        events = currentEvents()
    )

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            repository.importBackupJson(json)
                .onSuccess { count ->
                    syncNotifications()
                    showMessage("Восстановлено записей: $count")
                }
                .onFailure { showMessage("Ошибка импорта JSON: ${it.localizedMessage ?: "неверный формат"}") }
        }
    }

    // --- NEO AI ---
    private fun buildContextIfPermitted(): NeoContextSnapshot? {
        val profile = currentProfileOrDefault()
        if (!profile.aiDataConsent) return null
        val todayDay = NeoDateUtils.currentDayOfWeekMon1()
        val now = System.currentTimeMillis()
        return NeoContextSnapshot(
            userName = profile.displayName,
            lessonsToday = currentLessons().filter { it.dayOfWeek == todayDay },
            activeHomework = currentHomework().filter { !it.completed },
            activeTasks = currentTasks().filter { it.status != TaskStatus.DONE.name },
            habits = currentHabits(),
            goals = currentGoals(),
            upcomingEvents = currentEvents().filter { it.endEpochMillis >= now }.sortedBy { it.startEpochMillis }
        )
    }

    fun sendAiMessage(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || _aiChatState.value is AiChatUiState.Loading || _aiChatState.value is AiChatUiState.Streaming) {
            return
        }
        val profile = currentProfileOrDefault()
        val style = AiStyle.fromRaw(profile.aiStyle)
        val priorHistory = _chatMessages.value
        val userMsg = NeoChatMessage(
            id = UUID.randomUUID().toString(),
            fromUser = true,
            text = trimmed
        )
        _chatMessages.value = priorHistory + userMsg
        _aiChatState.value = AiChatUiState.Loading

        viewModelScope.launch {
            try {
                val reply = aiRepository.sendMessageStream(
                    history = priorHistory,
                    userMessage = trimmed,
                    style = style,
                    contextSnapshot = buildContextIfPermitted(),
                    onChunk = { partial ->
                        _aiChatState.value = AiChatUiState.Streaming(partial)
                    }
                )
                if (reply.isNotBlank()) {
                    _chatMessages.value = _chatMessages.value + NeoChatMessage(
                        id = UUID.randomUUID().toString(),
                        fromUser = false,
                        text = reply
                    )
                    _aiChatState.value = AiChatUiState.Idle
                } else {
                    _aiChatState.value = AiChatUiState.Error("Модель вернула пустой ответ. Попробуйте переформулировать запрос.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "NEO AI timed out", e)
                _aiChatState.value = AiChatUiState.Error("Превышено время ожидания ответа NEO AI. Проверьте сеть и попробуйте снова.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "NEO AI generation failed", e)
                _aiChatState.value = AiChatUiState.Error(
                    e.localizedMessage ?: "Не удалось получить ответ от NEO AI."
                )
            }
        }
    }

    fun refreshDailyAiRecommendation() {
        val profile = currentProfileOrDefault()
        if (!profile.aiDataConsent) {
            _dailyRecError.value = "Разрешите NEO AI учитывать данные NEO LIFE, чтобы получать персональный фокус дня."
            return
        }
        if (_dailyRecLoading.value) return
        val context = buildContextIfPermitted() ?: return
        _dailyRecLoading.value = true
        _dailyRecError.value = null

        viewModelScope.launch {
            try {
                val rec = aiRepository.generateDailyRecommendation(
                    style = AiStyle.CONCISE,
                    contextSnapshot = context
                )
                if (rec.isNotBlank()) {
                    _dailyRecommendation.value = rec
                } else {
                    _dailyRecError.value = "Не удалось сформировать рекомендацию."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Daily recommendation timed out", e)
                _dailyRecError.value = "Истекло время ожидания ответа NEO AI."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Daily recommendation failed", e)
                _dailyRecError.value = e.localizedMessage ?: "Ошибка подключения к NEO AI."
            } finally {
                _dailyRecLoading.value = false
            }
        }
    }

    fun clearAiChat() {
        _chatMessages.value = emptyList()
        _aiChatState.value = AiChatUiState.Idle
        showMessage("История диалога NEO AI очищена")
    }
}
