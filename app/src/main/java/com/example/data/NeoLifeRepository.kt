package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class NeoLifeRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Требуется вход через Google для доступа к данным.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> observeSubcollection(
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/$collectionName"
        emitAll(
            userDoc(uid).collection(collectionName)
                .snapshots()
                .map { snap ->
                    snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeLessons(): Flow<List<Lesson>> = observeSubcollection("lessons", Lesson::class.java)
    fun observeHomework(): Flow<List<HomeworkItem>> = observeSubcollection("homework", HomeworkItem::class.java)
    fun observeExams(): Flow<List<ExamItem>> = observeSubcollection("exams", ExamItem::class.java)
    fun observeGrades(): Flow<List<GradeItem>> = observeSubcollection("grades", GradeItem::class.java)
    fun observeTasks(): Flow<List<TaskItem>> = observeSubcollection("tasks", TaskItem::class.java)
    fun observeHabits(): Flow<List<HabitItem>> = observeSubcollection("habits", HabitItem::class.java)
    fun observeNotes(): Flow<List<NoteItem>> = observeSubcollection("notes", NoteItem::class.java)
    fun observeGoals(): Flow<List<GoalItem>> = observeSubcollection("goals", GoalItem::class.java)
    fun observeEvents(): Flow<List<CalendarEventItem>> = observeSubcollection("events", CalendarEventItem::class.java)
    fun observeAiConversations(): Flow<List<AiConversation>> = observeSubcollection("ai_conversations", AiConversation::class.java)
    fun observeAiMessages(): Flow<List<AiStoredMessage>> = observeSubcollection("ai_messages", AiStoredMessage::class.java)
    fun observeMemoryFacts(): Flow<List<MemoryFact>> = observeSubcollection("memory_facts", MemoryFact::class.java)
    fun observeMemoryLogs(): Flow<List<MemoryLogItem>> = observeSubcollection("memory_logs", MemoryLogItem::class.java)

    suspend fun saveProfile(profile: UserProfile): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val existing = ref.get().await()
            val cleanName = profile.displayName.trim().take(80)
            val cleanGrade = profile.gradeOrRole.trim().take(80)
            val cleanAvatar = profile.avatarUri.trim().take(1000)
            val cleanCats = profile.preferredCategories.take(10)
            val lead = profile.reminderLeadMinutes.coerceIn(0, 180)
            val manualModel = profile.manualModelId.trim().ifBlank { "gemini-4-hydrogen" }.take(80)
            val defaultModel = profile.defaultModelId.trim().ifBlank { "gemini-4-hydrogen" }.take(80)
            val complexModel = profile.complexModelId.trim().ifBlank { "gemini-4-hydrogen" }.take(80)
            val homeworkModel = profile.homeworkModelId.trim().ifBlank { "gemini-4-hydrogen" }.take(80)
            val visionModel = profile.visionModelId.trim().ifBlank { "gemini-4-hydrogen" }.take(80)

            val commonFields = mapOf(
                "displayName" to cleanName,
                "gradeOrRole" to cleanGrade,
                "avatarUri" to cleanAvatar,
                "onboardingCompleted" to profile.onboardingCompleted,
                "preferredCategories" to cleanCats,
                "aiDataConsent" to profile.aiDataConsent,
                "aiStyle" to AiStyle.fromRaw(profile.aiStyle).name,
                "themeMode" to ThemeMode.fromRaw(profile.themeMode).name,
                "uiDensity" to UiDensity.fromRaw(profile.uiDensity).name,
                "notifyLessons" to profile.notifyLessons,
                "notifyHomework" to profile.notifyHomework,
                "notifyDeadlines" to profile.notifyDeadlines,
                "notifyEvents" to profile.notifyEvents,
                "notifyHabits" to profile.notifyHabits,
                "notifyTasks" to profile.notifyTasks,
                "reminderLeadMinutes" to lead,
                "autoModelRouting" to profile.autoModelRouting,
                "manualModelId" to manualModel,
                "defaultModelId" to defaultModel,
                "complexModelId" to complexModel,
                "homeworkModelId" to homeworkModel,
                "visionModelId" to visionModel,
                "memoryEnabled" to profile.memoryEnabled,
                "activeStudyMode" to StudyMode.fromRaw(profile.activeStudyMode).name,
                "includeGradesInAi" to profile.includeGradesInAi,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (existing.exists()) {
                ref.update(commonFields).await()
            } else {
                ref.set(
                    commonFields + mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- LESSONS ---
    suspend fun saveLesson(lesson: Lesson): Result<Unit> = writeSubdoc(
        collection = "lessons",
        docId = lesson.id,
        fields = mapOf(
            "subject" to lesson.subject.trim().take(100),
            "dayOfWeek" to lesson.dayOfWeek.coerceIn(1, 7),
            "startMinutes" to lesson.startMinutes.coerceIn(0, 1438),
            "endMinutes" to lesson.endMinutes.coerceIn(lesson.startMinutes.coerceIn(0, 1438) + 1, 1440),
            "room" to lesson.room.trim().take(40),
            "teacher" to lesson.teacher.trim().take(100),
            "status" to if (lesson.status == "CANCELLED") "CANCELLED" else "ACTIVE"
        )
    )

    suspend fun deleteLesson(id: String): Result<Unit> = deleteSubdoc("lessons", id)

    // --- HOMEWORK ---
    suspend fun saveHomework(hw: HomeworkItem): Result<Unit> = writeSubdoc(
        collection = "homework",
        docId = hw.id,
        fields = mapOf(
            "subject" to hw.subject.trim().take(100),
            "title" to hw.title.trim().take(160),
            "description" to hw.description.trim().take(1000),
            "dueEpochMillis" to hw.dueEpochMillis.coerceAtLeast(0L),
            "completed" to hw.completed,
            "reminderEnabled" to hw.reminderEnabled
        )
    )

    suspend fun toggleHomework(id: String, completed: Boolean): Result<Unit> =
        updateSubdocFields("homework", id, mapOf("completed" to completed))

    suspend fun deleteHomework(id: String): Result<Unit> = deleteSubdoc("homework", id)

    // --- EXAMS ---
    suspend fun saveExam(exam: ExamItem): Result<Unit> = writeSubdoc(
        collection = "exams",
        docId = exam.id,
        fields = mapOf(
            "subject" to exam.subject.trim().take(100),
            "title" to exam.title.trim().take(160),
            "examType" to ExamType.fromRaw(exam.examType).name,
            "dateEpochMillis" to exam.dateEpochMillis.coerceAtLeast(0L),
            "room" to exam.room.trim().take(40),
            "notes" to exam.notes.trim().take(1000),
            "prepCompleted" to exam.prepCompleted,
            "reminderEnabled" to exam.reminderEnabled
        )
    )

    suspend fun toggleExamPrep(id: String, prepCompleted: Boolean): Result<Unit> =
        updateSubdocFields("exams", id, mapOf("prepCompleted" to prepCompleted))

    suspend fun deleteExam(id: String): Result<Unit> = deleteSubdoc("exams", id)

    // --- GRADES ---
    suspend fun saveGrade(grade: GradeItem): Result<Unit> = writeSubdoc(
        collection = "grades",
        docId = grade.id,
        fields = mapOf(
            "subject" to grade.subject.trim().take(100),
            "score" to grade.score.coerceIn(1.0, 100.0),
            "maxScore" to grade.maxScore.coerceIn(1.0, 100.0),
            "weight" to grade.weight.coerceIn(0.1, 10.0),
            "note" to grade.note.trim().take(300),
            "dateEpochMillis" to grade.dateEpochMillis.coerceAtLeast(0L)
        )
    )

    suspend fun deleteGrade(id: String): Result<Unit> = deleteSubdoc("grades", id)

    // --- TASKS ---
    suspend fun saveTask(task: TaskItem): Result<Unit> = writeSubdoc(
        collection = "tasks",
        docId = task.id,
        fields = mapOf(
            "title" to task.title.trim().take(160),
            "description" to task.description.trim().take(1000),
            "category" to TaskCategory.fromRaw(task.category).name,
            "priority" to TaskPriority.fromRaw(task.priority).name,
            "status" to TaskStatus.fromRaw(task.status).name,
            "dueEpochMillis" to task.dueEpochMillis.coerceAtLeast(0L),
            "reminderEnabled" to task.reminderEnabled,
            "recurrence" to TaskRecurrence.fromRaw(task.recurrence).name
        )
    )

    suspend fun updateTaskStatus(id: String, status: TaskStatus): Result<Unit> =
        updateSubdocFields("tasks", id, mapOf("status" to status.name))

    suspend fun deleteTask(id: String): Result<Unit> = deleteSubdoc("tasks", id)

    // --- HABITS ---
    suspend fun saveHabit(habit: HabitItem): Result<Unit> {
        val dates = habit.completedDates.distinct().sorted().takeLast(400)
        val (curStreak, bestStreak) = NeoDateUtils.computeStreaks(dates)
        return writeSubdoc(
            collection = "habits",
            docId = habit.id,
            fields = mapOf(
                "title" to habit.title.trim().take(120),
                "targetDaysPerWeek" to habit.targetDaysPerWeek.coerceIn(1, 7),
                "reminderMinutes" to habit.reminderMinutes.coerceIn(-1, 1439),
                "completedDates" to dates,
                "currentStreak" to curStreak.coerceIn(0, 10000),
                "bestStreak" to maxOf(bestStreak, habit.bestStreak).coerceIn(0, 10000)
            )
        )
    }

    suspend fun toggleHabitDate(habit: HabitItem, dateKey: String): Result<Unit> {
        val updated = if (habit.completedDates.contains(dateKey)) {
            habit.completedDates.filterNot { it == dateKey }
        } else {
            (habit.completedDates + dateKey).distinct().sorted().takeLast(400)
        }
        val (cur, best) = NeoDateUtils.computeStreaks(updated)
        return updateSubdocFields(
            "habits",
            habit.id,
            mapOf(
                "completedDates" to updated,
                "currentStreak" to cur.coerceIn(0, 10000),
                "bestStreak" to maxOf(best, habit.bestStreak).coerceIn(0, 10000)
            )
        )
    }

    suspend fun deleteHabit(id: String): Result<Unit> = deleteSubdoc("habits", id)

    // --- NOTES ---
    suspend fun saveNote(note: NoteItem): Result<Unit> = writeSubdoc(
        collection = "notes",
        docId = note.id,
        fields = mapOf(
            "title" to note.title.trim().take(160),
            "content" to note.content.trim().take(12000),
            "category" to note.category.trim().take(60),
            "colorTag" to NoteColorTag.fromRaw(note.colorTag).name,
            "pinned" to note.pinned,
            "checklistLines" to note.checklistLines.take(100),
            "linkedHomeworkId" to note.linkedHomeworkId.trim().take(128),
            "linkedSubject" to note.linkedSubject.trim().take(100)
        )
    )

    suspend fun toggleNotePinned(id: String, pinned: Boolean): Result<Unit> =
        updateSubdocFields("notes", id, mapOf("pinned" to pinned))

    suspend fun updateNoteChecklist(id: String, lines: List<String>): Result<Unit> =
        updateSubdocFields("notes", id, mapOf("checklistLines" to lines.take(100)))

    suspend fun deleteNote(id: String): Result<Unit> = deleteSubdoc("notes", id)

    // --- GOALS ---
    suspend fun saveGoal(goal: GoalItem): Result<Unit> = writeSubdoc(
        collection = "goals",
        docId = goal.id,
        fields = mapOf(
            "title" to goal.title.trim().take(160),
            "description" to goal.description.trim().take(1000),
            "category" to TaskCategory.fromRaw(goal.category).name,
            "targetDateEpochMillis" to goal.targetDateEpochMillis.coerceAtLeast(0L),
            "milestoneLines" to goal.milestoneLines.take(50)
        )
    )

    suspend fun updateGoalMilestones(id: String, lines: List<String>): Result<Unit> =
        updateSubdocFields("goals", id, mapOf("milestoneLines" to lines.take(50)))

    suspend fun deleteGoal(id: String): Result<Unit> = deleteSubdoc("goals", id)

    // --- CALENDAR EVENTS ---
    suspend fun saveEvent(event: CalendarEventItem): Result<Unit> {
        val start = event.startEpochMillis.coerceAtLeast(0L)
        val end = event.endEpochMillis.coerceAtLeast(start)
        return writeSubdoc(
            collection = "events",
            docId = event.id,
            fields = mapOf(
                "title" to event.title.trim().take(160),
                "description" to event.description.trim().take(1000),
                "startEpochMillis" to start,
                "endEpochMillis" to end,
                "category" to TaskCategory.fromRaw(event.category).name,
                "reminderEnabled" to event.reminderEnabled
            )
        )
    }

    suspend fun deleteEvent(id: String): Result<Unit> = deleteSubdoc("events", id)

    // --- AI CONVERSATIONS & MESSAGES ---
    suspend fun createOrUpdateAiConversation(conversation: AiConversation): Result<String> {
        var path = "users/unauthenticated/ai_conversations"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("ai_conversations")
            val fields = mapOf(
                "title" to conversation.title.trim().ifBlank { "Новый диалог" }.take(140),
                "studyMode" to StudyMode.fromRaw(conversation.studyMode).name,
                "linkedHomeworkId" to conversation.linkedHomeworkId.trim().take(128),
                "lastModelId" to conversation.lastModelId.trim().ifBlank { "gemini-4-hydrogen" }.take(80),
                "preview" to conversation.preview.trim().take(240),
                "messageCount" to conversation.messageCount.coerceIn(0, 10000),
                "lastActivityMillis" to conversation.lastActivityMillis.coerceAtLeast(0L)
            )
            if (conversation.id.isBlank()) {
                val ref = col.document()
                path = ref.path
                ref.set(
                    fields + mapOf(
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(ref.id)
            } else {
                val ref = col.document(conversation.id)
                path = ref.path
                ref.update(fields + ("updatedAt" to FieldValue.serverTimestamp())).await()
                Result.success(conversation.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAiMessage(message: AiStoredMessage): Result<String> {
        var path = "users/unauthenticated/ai_messages"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("ai_messages")
            val ref = if (message.id.isBlank()) col.document() else col.document(message.id)
            path = ref.path
            val cleanText = message.text.trim().ifBlank { "…" }.take(20000)
            val fields = mapOf(
                "conversationId" to message.conversationId.trim().take(128),
                "role" to if (message.role == "assistant") "assistant" else "user",
                "text" to cleanText,
                "modelId" to message.modelId.trim().take(80),
                "studyMode" to StudyMode.fromRaw(message.studyMode).name,
                "attachmentSummary" to message.attachmentSummary.trim().take(300),
                "clientTimestampMillis" to message.clientTimestampMillis.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(fields).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAiConversationWithMessages(
        conversationId: String,
        messageIds: List<String>
    ): Result<Unit> {
        var path = "users/unauthenticated/ai_conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val convRef = userDoc(uid).collection("ai_conversations").document(conversationId)
            path = convRef.path
            batch.delete(convRef)
            messageIds.take(400).forEach { msgId ->
                if (msgId.isNotBlank()) {
                    batch.delete(userDoc(uid).collection("ai_messages").document(msgId))
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- NEO MEMORY ---
    suspend fun saveMemoryFact(fact: MemoryFact): Result<Unit> {
        val cleanContent = fact.content.trim().take(500)
        if (cleanContent.length < 2) {
            return Result.failure(IllegalArgumentException("Текст факта памяти слишком короткий"))
        }
        val cleanSource = if (fact.source in listOf("dialog", "command", "manual")) fact.source else "manual"
        val res = writeSubdoc(
            collection = "memory_facts",
            docId = fact.id,
            fields = mapOf(
                "category" to MemoryCategory.fromRaw(fact.category).name,
                "content" to cleanContent,
                "source" to cleanSource
            )
        )
        if (res.isSuccess) {
            appendMemoryLog(
                action = if (fact.id.isBlank()) "added" else "edited",
                summary = "${MemoryCategory.fromRaw(fact.category).labelRu}: ${cleanContent.take(120)}"
            )
        }
        return res
    }

    suspend fun deleteMemoryFact(fact: MemoryFact): Result<Unit> {
        val res = deleteSubdoc("memory_facts", fact.id)
        if (res.isSuccess) {
            appendMemoryLog(
                action = "deleted",
                summary = "Удалено: ${fact.content.take(120)}"
            )
        }
        return res
    }

    suspend fun clearAllMemoryFacts(facts: List<MemoryFact>): Result<Unit> {
        var path = "users/unauthenticated/memory_facts"
        return try {
            val uid = requireUserId()
            path = "users/$uid/memory_facts"
            facts.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { f ->
                    if (f.id.isNotBlank()) {
                        batch.delete(userDoc(uid).collection("memory_facts").document(f.id))
                    }
                }
                batch.commit().await()
            }
            appendMemoryLog("cleared", "Очищено фактов памяти: ${facts.size}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun appendMemoryLog(action: String, summary: String): Result<Unit> {
        val cleanAction = if (action in listOf("added", "edited", "deleted", "cleared")) action else "added"
        return writeSubdoc(
            collection = "memory_logs",
            docId = "",
            fields = mapOf(
                "action" to cleanAction,
                "summary" to summary.trim().ifBlank { "Изменение памяти" }.take(300),
                "timestampMillis" to System.currentTimeMillis()
            )
        )
    }

    // --- GENERIC HELPERS ---
    private suspend fun writeSubdoc(
        collection: String,
        docId: String,
        fields: Map<String, Any>
    ): Result<Unit> {
        var path = "users/unauthenticated/$collection"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection(collection)
            if (docId.isBlank()) {
                val ref = col.document()
                path = ref.path
                val payload = fields + mapOf(
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                val ref = col.document(docId)
                path = ref.path
                val payload = fields + mapOf("updatedAt" to FieldValue.serverTimestamp())
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (docId.isBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    private suspend fun updateSubdocFields(
        collection: String,
        docId: String,
        fields: Map<String, Any>
    ): Result<Unit> {
        var path = "users/unauthenticated/$collection/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "Document ID is blank" }
            val ref = userDoc(uid).collection(collection).document(docId)
            path = ref.path
            ref.update(fields + ("updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteSubdoc(collection: String, docId: String): Result<Unit> {
        var path = "users/unauthenticated/$collection/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "Document ID is blank" }
            val ref = userDoc(uid).collection(collection).document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- JSON BACKUP EXPORT & IMPORT (v3) ---
    fun buildBackupJson(
        profile: UserProfile?,
        lessons: List<Lesson>,
        homework: List<HomeworkItem>,
        exams: List<ExamItem>,
        grades: List<GradeItem>,
        tasks: List<TaskItem>,
        habits: List<HabitItem>,
        notes: List<NoteItem>,
        goals: List<GoalItem>,
        events: List<CalendarEventItem>,
        memoryFacts: List<MemoryFact>
    ): String {
        val root = JSONObject()
        root.put("app", "NEO LIFE")
        root.put("schemaVersion", 3)
        root.put("exportedAtMillis", System.currentTimeMillis())

        profile?.let { p ->
            root.put("profile", JSONObject().apply {
                put("displayName", p.displayName)
                put("gradeOrRole", p.gradeOrRole)
                put("themeMode", p.themeMode)
                put("uiDensity", p.uiDensity)
                put("aiStyle", p.aiStyle)
                put("reminderLeadMinutes", p.reminderLeadMinutes)
                put("autoModelRouting", p.autoModelRouting)
                put("manualModelId", p.manualModelId)
                put("memoryEnabled", p.memoryEnabled)
            })
        }

        root.put("lessons", JSONArray().apply {
            lessons.forEach {
                put(JSONObject().apply {
                    put("subject", it.subject)
                    put("dayOfWeek", it.dayOfWeek)
                    put("startMinutes", it.startMinutes)
                    put("endMinutes", it.endMinutes)
                    put("room", it.room)
                    put("teacher", it.teacher)
                    put("status", it.status)
                })
            }
        })

        root.put("homework", JSONArray().apply {
            homework.forEach {
                put(JSONObject().apply {
                    put("subject", it.subject)
                    put("title", it.title)
                    put("description", it.description)
                    put("dueEpochMillis", it.dueEpochMillis)
                    put("completed", it.completed)
                    put("reminderEnabled", it.reminderEnabled)
                })
            }
        })

        root.put("exams", JSONArray().apply {
            exams.forEach {
                put(JSONObject().apply {
                    put("subject", it.subject)
                    put("title", it.title)
                    put("examType", it.examType)
                    put("dateEpochMillis", it.dateEpochMillis)
                    put("room", it.room)
                    put("notes", it.notes)
                    put("prepCompleted", it.prepCompleted)
                    put("reminderEnabled", it.reminderEnabled)
                })
            }
        })

        root.put("grades", JSONArray().apply {
            grades.forEach {
                put(JSONObject().apply {
                    put("subject", it.subject)
                    put("score", it.score)
                    put("maxScore", it.maxScore)
                    put("weight", it.weight)
                    put("note", it.note)
                    put("dateEpochMillis", it.dateEpochMillis)
                })
            }
        })

        root.put("tasks", JSONArray().apply {
            tasks.forEach {
                put(JSONObject().apply {
                    put("title", it.title)
                    put("description", it.description)
                    put("category", it.category)
                    put("priority", it.priority)
                    put("status", it.status)
                    put("dueEpochMillis", it.dueEpochMillis)
                    put("reminderEnabled", it.reminderEnabled)
                    put("recurrence", it.recurrence)
                })
            }
        })

        root.put("habits", JSONArray().apply {
            habits.forEach {
                put(JSONObject().apply {
                    put("title", it.title)
                    put("targetDaysPerWeek", it.targetDaysPerWeek)
                    put("reminderMinutes", it.reminderMinutes)
                    put("completedDates", JSONArray(it.completedDates))
                })
            }
        })

        root.put("notes", JSONArray().apply {
            notes.forEach {
                put(JSONObject().apply {
                    put("title", it.title)
                    put("content", it.content)
                    put("category", it.category)
                    put("colorTag", it.colorTag)
                    put("pinned", it.pinned)
                    put("checklistLines", JSONArray(it.checklistLines))
                    put("linkedHomeworkId", it.linkedHomeworkId)
                    put("linkedSubject", it.linkedSubject)
                })
            }
        })

        root.put("goals", JSONArray().apply {
            goals.forEach {
                put(JSONObject().apply {
                    put("title", it.title)
                    put("description", it.description)
                    put("category", it.category)
                    put("targetDateEpochMillis", it.targetDateEpochMillis)
                    put("milestoneLines", JSONArray(it.milestoneLines))
                })
            }
        })

        root.put("events", JSONArray().apply {
            events.forEach {
                put(JSONObject().apply {
                    put("title", it.title)
                    put("description", it.description)
                    put("startEpochMillis", it.startEpochMillis)
                    put("endEpochMillis", it.endEpochMillis)
                    put("category", it.category)
                    put("reminderEnabled", it.reminderEnabled)
                })
            }
        })

        root.put("memoryFacts", JSONArray().apply {
            memoryFacts.forEach {
                put(JSONObject().apply {
                    put("category", it.category)
                    put("content", it.content)
                    put("source", it.source)
                })
            }
        })

        return root.toString(2)
    }

    suspend fun importBackupJson(jsonString: String): Result<Int> {
        return try {
            requireUserId()
            val root = JSONObject(jsonString)
            var count = 0

            root.optJSONArray("lessons")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val subject = o.optString("subject").trim()
                    if (subject.isNotEmpty()) {
                        saveLesson(
                            Lesson(
                                subject = subject,
                                dayOfWeek = o.optInt("dayOfWeek", 1),
                                startMinutes = o.optInt("startMinutes", 510),
                                endMinutes = o.optInt("endMinutes", 555),
                                room = o.optString("room"),
                                teacher = o.optString("teacher"),
                                status = o.optString("status", "ACTIVE")
                            )
                        )
                        count++
                    }
                }
            }

            root.optJSONArray("homework")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title").trim()
                    val subject = o.optString("subject").trim()
                    if (title.isNotEmpty() && subject.isNotEmpty()) {
                        saveHomework(
                            HomeworkItem(
                                subject = subject,
                                title = title,
                                description = o.optString("description"),
                                dueEpochMillis = o.optLong("dueEpochMillis", 0L),
                                completed = o.optBoolean("completed", false),
                                reminderEnabled = o.optBoolean("reminderEnabled", true)
                            )
                        )
                        count++
                    }
                }
            }

            root.optJSONArray("exams")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title").trim()
                    val subject = o.optString("subject").trim()
                    if (title.isNotEmpty() && subject.isNotEmpty()) {
                        saveExam(
                            ExamItem(
                                subject = subject,
                                title = title,
                                examType = o.optString("examType", ExamType.TEST.name),
                                dateEpochMillis = o.optLong("dateEpochMillis", System.currentTimeMillis() + 86_400_000L),
                                room = o.optString("room"),
                                notes = o.optString("notes"),
                                prepCompleted = o.optBoolean("prepCompleted", false),
                                reminderEnabled = o.optBoolean("reminderEnabled", true)
                            )
                        )
                        count++
                    }
                }
            }

            root.optJSONArray("grades")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val subject = o.optString("subject").trim()
                    if (subject.isNotEmpty()) {
                        saveGrade(
                            GradeItem(
                                subject = subject,
                                score = o.optDouble("score", 5.0),
                                maxScore = o.optDouble("maxScore", 5.0),
                                weight = o.optDouble("weight", 1.0),
                                note = o.optString("note"),
                                dateEpochMillis = o.optLong("dateEpochMillis", System.currentTimeMillis())
                            )
                        )
                        count++
                    }
                }
            }

            root.optJSONArray("tasks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title").trim()
                    if (title.isNotEmpty()) {
                        saveTask(
                            TaskItem(
                                title = title,
                                description = o.optString("description"),
                                category = o.optString("category", TaskCategory.STUDY.name),
                                priority = o.optString("priority", TaskPriority.MEDIUM.name),
                                status = o.optString("status", TaskStatus.TODO.name),
                                dueEpochMillis = o.optLong("dueEpochMillis", 0L),
                                reminderEnabled = o.optBoolean("reminderEnabled", false),
                                recurrence = o.optString("recurrence", TaskRecurrence.NONE.name)
                            )
                        )
                        count++
                    }
                }
            }

            root.optJSONArray("habits")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title").trim()
                    if (title.isNotEmpty()) {
                        val datesArr = o.optJSONArray("completedDates")
                        val dates = buildList {
                            if (datesArr != null) {
                                for (j in 0 until datesArr.length()) add(datesArr.optString(j))
                            }
                        }
                        saveHabit(
                            HabitItem(
                                title = title,
                                targetDaysPerWeek = o.optInt("targetDaysPerWeek", 7),
                                reminderMinutes = o.optInt("reminderMinutes", -1),
                                completedDates = dates
                            )
                        )
                        count++
                    }
                }
            }

            root.optJSONArray("notes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val linesArr = o.optJSONArray("checklistLines")
                    val lines = buildList {
                        if (linesArr != null) {
                            for (j in 0 until linesArr.length()) add(linesArr.optString(j))
                        }
                    }
                    saveNote(
                        NoteItem(
                            title = o.optString("title"),
                            content = o.optString("content"),
                            category = o.optString("category", "Личное"),
                            colorTag = o.optString("colorTag", NoteColorTag.EMERALD.name),
                            pinned = o.optBoolean("pinned", false),
                            checklistLines = lines,
                            linkedHomeworkId = o.optString("linkedHomeworkId"),
                            linkedSubject = o.optString("linkedSubject")
                        )
                    )
                    count++
                }
            }

            root.optJSONArray("goals")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title").trim()
                    if (title.isNotEmpty()) {
                        val linesArr = o.optJSONArray("milestoneLines")
                        val lines = buildList {
                            if (linesArr != null) {
                                for (j in 0 until linesArr.length()) add(linesArr.optString(j))
                            }
                        }
                        saveGoal(
                            GoalItem(
                                title = title,
                                description = o.optString("description"),
                                category = o.optString("category", TaskCategory.PERSONAL.name),
                                targetDateEpochMillis = o.optLong("targetDateEpochMillis", 0L),
                                milestoneLines = lines
                            )
                        )
                        count++
                    }
                }
            }

            root.optJSONArray("events")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title").trim()
                    if (title.isNotEmpty()) {
                        saveEvent(
                            CalendarEventItem(
                                title = title,
                                description = o.optString("description"),
                                startEpochMillis = o.optLong("startEpochMillis", System.currentTimeMillis()),
                                endEpochMillis = o.optLong("endEpochMillis", System.currentTimeMillis() + 3600000L),
                                category = o.optString("category", TaskCategory.PERSONAL.name),
                                reminderEnabled = o.optBoolean("reminderEnabled", true)
                            )
                        )
                        count++
                    }
                }
            }

            root.optJSONArray("memoryFacts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val content = o.optString("content").trim()
                    if (content.length >= 2) {
                        saveMemoryFact(
                            MemoryFact(
                                category = o.optString("category", MemoryCategory.USEFUL_CONTEXT.name),
                                content = content,
                                source = "manual"
                            )
                        )
                        count++
                    }
                }
            }

            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
