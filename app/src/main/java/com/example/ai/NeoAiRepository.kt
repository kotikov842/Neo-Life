package com.example.ai

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.example.data.AiStyle
import com.example.data.CalendarEventItem
import com.example.data.ExamItem
import com.example.data.ExamType
import com.example.data.GoalItem
import com.example.data.GradeItem
import com.example.data.HabitItem
import com.example.data.HomeworkAgentMode
import com.example.data.HomeworkItem
import com.example.data.Lesson
import com.example.data.MemoryCategory
import com.example.data.MemoryFact
import com.example.data.NeoDateUtils
import com.example.data.PendingMemoryProposal
import com.example.data.StudyMode
import com.example.data.TaskItem
import com.example.data.TaskStatus
import com.example.data.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "NeoAiRepository"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val STREAM_UI_THROTTLE_MS = 55L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class AiModelUnavailableException(
    val requestedModelId: String,
    val suggestedFallbackModelId: String,
    message: String
) : Exception(message)

data class NeoAiContextSnapshot(
    val profile: UserProfile?,
    val lessons: List<Lesson>,
    val homework: List<HomeworkItem>,
    val exams: List<ExamItem>,
    val grades: List<GradeItem>,
    val tasks: List<TaskItem>,
    val habits: List<HabitItem>,
    val goals: List<GoalItem>,
    val events: List<CalendarEventItem>,
    val memoryFacts: List<MemoryFact>
)

data class ChatTurnInput(
    val role: String, // "user" or "model"
    val text: String
)

data class StreamReplyResult(
    val text: String,
    val actualModelId: String,
    val usedFallback: Boolean
)

data class ParsedDiaryImport(
    val lessons: List<Lesson>,
    val homework: List<HomeworkItem>,
    val noteSummary: String
)

class NeoAiRepository : NeoAiProvider {

    override val providerId: String = "firebase_gemini"
    override val providerDisplayName: String = "Google Gemini (Firebase AI Logic)"

    override fun supportedModels(): List<AiModelInfo> = GeminiModelCatalog.models

    private fun thinkingLevelForModel(modelId: String): ThinkingLevel = when (modelId) {
        GeminiModelCatalog.MODEL_FLASH_LITE -> ThinkingLevel.MINIMAL
        // NEVER set ThinkingLevel.MINIMAL on gemini-4-hydrogen, gemini-3.8-flash, or gemini-4-argon (HTTP 400)
        else -> ThinkingLevel.LOW
    }

    private fun buildGenerativeModel(
        modelId: String,
        systemPrompt: String
    ): GenerativeModel {
        val level = thinkingLevelForModel(modelId)
        return Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPrompt) }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun isBillingOrAccessFailure(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return "billing" in msg ||
            "blaze" in msg ||
            "not found" in msg ||
            "permission" in msg ||
            "403" in msg ||
            "404" in msg
    }

    private fun buildSystemPrompt(
        studyMode: StudyMode,
        aiStyle: AiStyle,
        homeworkMode: HomeworkAgentMode?,
        contextDataBlock: String,
        memoryBlock: String
    ): String = buildString {
        appendLine("Ты — NEO AI 3.0, умный персональный ассистент экосистемы NEO LIFE. Отвечай на русском языке, чётко, уважительно, структурно и по делу.")
        appendLine("Никогда не выдумывай уроки, оценки, домашние задания или события пользователя, если их нет в предоставленном контексте.")

        when (aiStyle) {
            AiStyle.CONCISE -> appendLine("Стиль ответа: максимально кратко, тезисами, без лишней воды.")
            AiStyle.DETAILED -> appendLine("Стиль ответа: подробно, с примерами, аргументацией и аккуратной структурой.")
            AiStyle.BALANCED -> appendLine("Стиль ответа: сбалансированный — структурировано, ясно и практично.")
        }

        appendLine()
        appendLine(
            when (studyMode) {
                StudyMode.GENERAL -> "Режим: Свободный универсальный ассистент."
                StudyMode.TEACHER -> "Режим УЧИТЕЛЬ: объясняй понятия простым и ясным языком, приводи 1–2 наглядных примера, указывай частые ошибки и в конце предлагай короткий вопрос для самопроверки."
                StudyMode.SOLVER -> "Режим РЕШАТЕЛЬ: разбирай задачи строго по шагам (Дано → Формулы/Идея → Пошаговое решение → Проверка → Ответ). Проверяй вычисления."
                StudyMode.HOMEWORK -> "Режим ДОМАШКА: помогай выполнить реальное школьное домашнее задание аккуратно, понятно и в соответствии с выбранным уровнем помощи."
                StudyMode.EXAM_PREP -> "Режим ПОДГОТОВКА К КОНТРОЛЬНОЙ: структурируй главные формулы и определения, выделяй типичные ловушки на контрольных и предлагай короткие тренировочные задания."
                StudyMode.PLANNER -> "Режим ПЛАНИРОВЩИК: строй реалистичный план по времени с учётом уроков, перемен, дедлайнов ДЗ, контрольных и отдыха."
            }
        )

        if (homeworkMode != null) {
            appendLine()
            appendLine(
                when (homeworkMode) {
                    HomeworkAgentMode.HINTS -> "ФОРМАТ HOMEWORK AGENT — ПОДСКАЗКИ: НЕ пиши сразу финальный готовый ответ. Дай 2–4 наводящие подсказки и первый шаг, чтобы ученик сам пришёл к решению."
                    HomeworkAgentMode.EXPLAIN -> "ФОРМАТ HOMEWORK AGENT — ОБЪЯСНЕНИЕ: объясни правило, теорию и смысл условия задания, покажи аналогичный мини-пример, чтобы ученик понял логику."
                    HomeworkAgentMode.STEP_BY_STEP -> "ФОРМАТ HOMEWORK AGENT — ПОШАГОВОЕ РЕШЕНИЕ: разбери задание по пронумерованным шагам с объяснением каждого действия и проверкой результата."
                    HomeworkAgentMode.FULL_SOLUTION -> "ФОРМАТ HOMEWORK AGENT — ПОЛНЫЙ ВАРИАНТ ОТВЕТА: дай чистый, готовый к записи в тетрадь/заметки структурированный вариант решения и краткую проверку."
                }
            )
        }

        if (memoryBlock.isNotBlank()) {
            appendLine()
            appendLine(memoryBlock)
        }

        if (contextDataBlock.isNotBlank()) {
            appendLine()
            appendLine(contextDataBlock)
        }
    }

    private fun buildContextBlock(
        snapshot: NeoAiContextSnapshot,
        linkedHomework: HomeworkItem?
    ): String {
        val profile = snapshot.profile
        val sb = StringBuilder()

        if (linkedHomework != null) {
            sb.appendLine("=== АКТИВНОЕ ДОМАШНЕЕ ЗАДАНИЕ (HOMEWORK AGENT) ===")
            sb.appendLine("Предмет: ${linkedHomework.subject}")
            sb.appendLine("Задание: ${linkedHomework.title}")
            if (linkedHomework.description.isNotBlank()) {
                sb.appendLine("Подробности: ${linkedHomework.description}")
            }
            sb.appendLine("Срок сдачи: ${NeoDateUtils.formatDateRu(linkedHomework.dueEpochMillis)}")
            sb.appendLine("Статус: ${if (linkedHomework.completed) "Выполнено" else "В работе"}")
            sb.appendLine()
        }

        if (profile?.aiDataConsent != true) {
            return sb.toString()
        }

        val todayDay = NeoDateUtils.currentDayOfWeekMon1()
        val nowMillis = System.currentTimeMillis()
        val todayLessons = snapshot.lessons
            .filter { it.dayOfWeek == todayDay && it.status != "CANCELLED" }
            .sortedBy { it.startMinutes }
        val activeHw = snapshot.homework
            .filter { !it.completed }
            .sortedBy { if (it.dueEpochMillis > 0L) it.dueEpochMillis else Long.MAX_VALUE }
            .take(10)
        val upcomingExams = snapshot.exams
            .filter { !it.prepCompleted && it.dateEpochMillis >= nowMillis - 86_400_000L }
            .sortedBy { it.dateEpochMillis }
            .take(8)
        val activeTasks = snapshot.tasks
            .filter { it.status != TaskStatus.DONE.name }
            .take(10)

        sb.appendLine("=== РЕАЛЬНЫЕ ДАННЫЕ ПОЛЬЗОВАТЕЛЯ NEO LIFE ===")
        sb.appendLine("Имя: ${profile.displayName.ifBlank { "Пользователь" }} | Класс/роль: ${profile.gradeOrRole.ifBlank { "не указано" }}")
        sb.appendLine("Сегодня: ${NeoDateUtils.formatFullDateHeaderRu()} (${NeoDateUtils.dayOfWeekFullRu(todayDay)}), сейчас ${NeoDateUtils.formatMinutes(NeoDateUtils.currentMinutesOfDay())}")

        sb.appendLine("\nУроки сегодня (${todayLessons.size}):")
        if (todayLessons.isEmpty()) {
            sb.appendLine("- Уроков на сегодня в расписании нет")
        } else {
            todayLessons.forEach {
                val roomStr = if (it.room.isNotBlank()) ", каб. ${it.room}" else ""
                sb.appendLine("- ${NeoDateUtils.formatMinutes(it.startMinutes)}–${NeoDateUtils.formatMinutes(it.endMinutes)}: ${it.subject}$roomStr")
            }
        }

        sb.appendLine("\nАктивные домашние задания (${activeHw.size}):")
        if (activeHw.isEmpty()) {
            sb.appendLine("- Активных ДЗ нет")
        } else {
            activeHw.forEach {
                val desc = if (it.description.isNotBlank()) " (${it.description.take(90)})" else ""
                sb.appendLine("- [${it.subject}] ${it.title}$desc — срок ${NeoDateUtils.formatDateRu(it.dueEpochMillis)}")
            }
        }

        sb.appendLine("\nБлижайшие контрольные и экзамены (${upcomingExams.size}):")
        if (upcomingExams.isEmpty()) {
            sb.appendLine("- Ближайших контрольных не записано")
        } else {
            upcomingExams.forEach {
                sb.appendLine("- [${ExamType.fromRaw(it.examType).labelRu}] ${it.subject}: ${it.title} — ${NeoDateUtils.formatDateRu(it.dateEpochMillis)}")
            }
        }

        if (profile.includeGradesInAi && snapshot.grades.isNotEmpty()) {
            val bySubject = snapshot.grades.groupBy { it.subject }
            sb.appendLine("\nСредние баллы по предметам (доступ разрешён пользователем):")
            bySubject.entries.take(10).forEach { (subj, list) ->
                val avg = list.sumOf { it.score * it.weight } / list.sumOf { it.weight }.coerceAtLeast(0.1)
                sb.appendLine("- $subj: ${String.format(java.util.Locale.US, "%.2f", avg)} (${list.size} оц.)")
            }
        }

        if (activeTasks.isNotEmpty()) {
            sb.appendLine("\nАктивные задачи (${activeTasks.size}):")
            activeTasks.forEach {
                sb.appendLine("- ${it.title} (приоритет ${it.priority}, срок ${NeoDateUtils.formatDateRu(it.dueEpochMillis)})")
            }
        }

        if (snapshot.goals.isNotEmpty()) {
            sb.appendLine("\nЦели (${snapshot.goals.size}):")
            snapshot.goals.take(5).forEach {
                sb.appendLine("- ${it.title}: ${(it.progressFraction() * 100).toInt()}%")
            }
        }

        if (snapshot.events.isNotEmpty()) {
            val upcomingEv = snapshot.events.filter { it.endEpochMillis >= nowMillis }.sortedBy { it.startEpochMillis }.take(5)
            if (upcomingEv.isNotEmpty()) {
                sb.appendLine("\nСобытия календаря:")
                upcomingEv.forEach {
                    sb.appendLine("- ${it.title} (${NeoDateUtils.formatDateTimeRu(it.startEpochMillis)})")
                }
            }
        }

        return sb.toString()
    }

    private fun buildUserMultimodalContent(
        userMessage: String,
        images: List<AiImageAttachment>,
        documents: List<AiDocumentAttachment>
    ): Content = content("user") {
        val textBuilder = StringBuilder()
        if (documents.isNotEmpty()) {
            documents.forEach { doc ->
                val pdf = doc.pdfBytes
                if (pdf != null) {
                    inlineData(pdf, "application/pdf")
                    textBuilder.appendLine("[Прикреплён PDF документ: ${doc.displayName}]")
                } else if (!doc.extractedText.isNullOrBlank()) {
                    textBuilder.appendLine("=== Содержимое файла «${doc.displayName}» ===")
                    textBuilder.appendLine(doc.extractedText.take(24_000))
                    textBuilder.appendLine("=== Конец файла ===")
                }
            }
        }
        images.forEach { img ->
            image(img.bitmap)
        }
        if (userMessage.isNotBlank()) {
            textBuilder.append(userMessage)
        } else if (images.isNotEmpty()) {
            textBuilder.append("Проанализируй прикреплённые изображения и подробно помоги с тем, что на них показано.")
        } else if (documents.isNotEmpty()) {
            textBuilder.append("Изучи прикреплённые документы и сделай чёткий структурированный разбор.")
        }
        text(textBuilder.toString().trim())
    }

    suspend fun streamChatReply(
        routingDecision: ModelRoutingDecision,
        studyMode: StudyMode,
        homeworkMode: HomeworkAgentMode?,
        linkedHomework: HomeworkItem?,
        history: List<ChatTurnInput>,
        userMessage: String,
        images: List<AiImageAttachment>,
        documents: List<AiDocumentAttachment>,
        contextSnapshot: NeoAiContextSnapshot,
        onPartialUpdate: (String) -> Unit
    ): StreamReplyResult {
        val aiStyle = AiStyle.fromRaw(contextSnapshot.profile?.aiStyle)
        val memoryBlock = NeoMemoryEngine.buildSelectiveMemoryBlock(
            facts = contextSnapshot.memoryFacts,
            userPrompt = userMessage,
            studyMode = studyMode,
            memoryEnabled = contextSnapshot.profile?.memoryEnabled ?: true
        )
        val contextBlock = buildContextBlock(contextSnapshot, linkedHomework)
        val systemPrompt = buildSystemPrompt(
            studyMode = studyMode,
            aiStyle = aiStyle,
            homeworkMode = homeworkMode,
            contextDataBlock = contextBlock,
            memoryBlock = memoryBlock
        )

        val chatHistory = history.takeLast(14).map { turn ->
            content(if (turn.role == "model") "model" else "user") { text(turn.text) }
        }
        val requestContent = buildUserMultimodalContent(userMessage, images, documents)

        val primaryId = routingDecision.model.id
        val primaryModel = buildGenerativeModel(primaryId, systemPrompt)

        suspend fun executeStream(model: GenerativeModel): String {
            val chat = model.startChat(history = chatHistory)
            val acc = StringBuilder()
            var lastEmitMs = 0L
            chat.sendMessageStream(requestContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    acc.append(delta)
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastEmitMs >= STREAM_UI_THROTTLE_MS) {
                        lastEmitMs = now
                        onPartialUpdate(acc.toString())
                    }
                }
            }
            val finalStr = acc.toString().trim()
            if (finalStr.isNotEmpty()) {
                onPartialUpdate(finalStr)
            }
            return finalStr
        }

        try {
            val text = withTimeout(PRIMARY_TIMEOUT_MS) { executeStream(primaryModel) }
            if (text.isBlank()) {
                throw IllegalStateException("Модель вернула пустой ответ.")
            }
            return StreamReplyResult(text = text, actualModelId = primaryId, usedFallback = false)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (routingDecision.isManualSelection && primaryId == GeminiModelCatalog.MODEL_FLASH_LITE) {
                throw e
            }
            Log.w(TAG, "Primary model $primaryId timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (routingDecision.model.requiresBlazeBilling && isBillingOrAccessFailure(e)) {
                throw AiModelUnavailableException(
                    requestedModelId = primaryId,
                    suggestedFallbackModelId = GeminiModelCatalog.MODEL_HYDROGEN,
                    message = "Модель ${routingDecision.model.displayName} требует активного тарифа Firebase Blaze или временно недоступна для этого проекта."
                )
            }
            if (routingDecision.isManualSelection && !isTransientAiFailure(e)) {
                throw e
            }
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model $primaryId transient failure; failing over", e)
        }

        // Automatic fallback to gemini-3.5-flash-lite on transient error or timeout
        val fallbackId = if (primaryId == GeminiModelCatalog.MODEL_FLASH_LITE) {
            GeminiModelCatalog.MODEL_HYDROGEN
        } else {
            GeminiModelCatalog.MODEL_FLASH_LITE
        }
        val fallbackModel = buildGenerativeModel(fallbackId, systemPrompt)
        val fallbackText = withTimeout(FALLBACK_TIMEOUT_MS) { executeStream(fallbackModel) }
        if (fallbackText.isBlank()) {
            throw IllegalStateException("Резервная модель вернула пустой ответ.")
        }
        return StreamReplyResult(text = fallbackText, actualModelId = fallbackId, usedFallback = true)
    }

    /**
     * Lightweight structured JSON extraction of 0..2 durable user facts for explicit confirmation.
     * Uses gemini-3.5-flash-lite with ThinkingLevel.MINIMAL and strict Schema.obj.
     */
    suspend fun extractMemoryCandidates(
        userMessage: String,
        assistantReply: String,
        existingFacts: List<MemoryFact>
    ): List<PendingMemoryProposal> {
        if (userMessage.trim().length < 12) return emptyList()
        if (NeoMemoryEngine.containsSensitiveSecret(userMessage)) return emptyList()

        val schema = Schema.obj(
            properties = mapOf(
                "facts" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "category" to Schema.enumeration(
                                values = MemoryCategory.entries.map { it.name },
                                description = "Категория долговременного факта"
                            ),
                            "content" to Schema.string(
                                description = "Короткая и точная формулировка долговременного факта о пользователе (до 140 символов)"
                            )
                        )
                    ),
                    description = "0-2 действительно полезных долговременных факта о пользователе. Не включай разовые вопросы, пароли, токены, секреты."
                )
            )
        )

        val extractorModel = Firebase.ai.generativeModel(
            modelName = GeminiModelCatalog.MODEL_FLASH_LITE,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )

        val existingBlock = existingFacts.take(20).joinToString("\n") { "- ${it.content}" }
        val prompt = buildString {
            appendLine("Проанализируй реплику пользователя и извлеки ТОЛЬКО устойчивые, долгосрочно полезные факты о нём (цели, экзамены, класс/курс, интересы, проекты, предпочтения стиля обучения или общения).")
            appendLine("Если в сообщении только разовый вопрос или задача без личной информации — верни пустой массив facts: [].")
            appendLine("СТРОГО ЗАПРЕЩЕНО сохранять пароли, API-ключи, токены, номера карт, паспортные данные или дубликаты уже известных фактов.")
            if (existingBlock.isNotBlank()) {
                appendLine("\nУже известно:\n$existingBlock")
            }
            appendLine("\nСообщение пользователя:\n${userMessage.take(800)}")
            appendLine("\nКраткий контекст ответа:\n${assistantReply.take(300)}")
        }

        return try {
            val rawJson = withTimeout(15_000L) {
                val sb = StringBuilder()
                extractorModel.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            if (rawJson.isBlank()) return emptyList()
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("facts") ?: return emptyList()
            buildList {
                for (i in 0 until minOf(arr.length(), 2)) {
                    val item = arr.optJSONObject(i) ?: continue
                    val content = item.optString("content").trim()
                    val cat = MemoryCategory.fromRaw(item.optString("category"))
                    if (content.length >= 6 &&
                        !NeoMemoryEngine.containsSensitiveSecret(content) &&
                        !NeoMemoryEngine.isDuplicateFact(content, existingFacts)
                    ) {
                        add(
                            PendingMemoryProposal(
                                id = UUID.randomUUID().toString(),
                                category = cat,
                                content = content.take(300),
                                source = "dialog"
                            )
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Background memory candidate extraction skipped: ${e.message}")
            emptyList()
        }
    }

    /**
     * Parses 1..3 screenshots of "Моя школа. Дневник" into structured lessons and homework via Gemini Vision JSON.
     */
    suspend fun parseDiaryScreenshots(
        images: List<Bitmap>
    ): ParsedDiaryImport {
        require(images.isNotEmpty()) { "Выберите хотя бы один скриншот дневника." }

        val diarySchema = Schema.obj(
            properties = mapOf(
                "lessons" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "subject" to Schema.string(description = "Название предмета"),
                            "dayOfWeek" to Schema.integer(description = "День недели от 1 (Пн) до 7 (Вс)"),
                            "startTime" to Schema.string(description = "Время начала в формате HH:mm"),
                            "endTime" to Schema.string(description = "Время окончания в формате HH:mm"),
                            "room" to Schema.string(description = "Кабинет, если указан"),
                            "teacher" to Schema.string(description = "Учитель, если указан")
                        ),
                        optionalProperties = listOf("room", "teacher")
                    )
                ),
                "homework" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "subject" to Schema.string(description = "Название предмета"),
                            "title" to Schema.string(description = "Текст домашнего задания"),
                            "daysFromToday" to Schema.integer(description = "Через сколько дней сдача (0=сегодня, 1=завтра, 2=послезавтра)")
                        ),
                        optionalProperties = listOf("daysFromToday")
                    )
                ),
                "noteSummary" to Schema.string(description = "Краткое резюме того, что распознано на скриншоте")
            )
        )

        fun buildDiaryModel(modelId: String): GenerativeModel = Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = diarySchema
                maxOutputTokens = 6144
                thinkingConfig = thinkingConfig {
                    thinkingLevel = thinkingLevelForModel(modelId)
                }
            }
        )

        val promptContent = content("user") {
            images.take(3).forEach { image(it) }
            text(
                "Распознай расписание уроков и домашние задания со скриншотов электронного дневника (например, «Моя школа. Дневник»). " +
                    "Сегодня ${NeoDateUtils.dayOfWeekFullRu(NeoDateUtils.currentDayOfWeekMon1())} (номер дня ${NeoDateUtils.currentDayOfWeekMon1()}). " +
                    "Извлекай только то, что реально видно на скриншотах. Не выдумывай отсутствующие уроки или ДЗ."
            )
        }

        val rawJson = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val sb = StringBuilder()
                buildDiaryModel(GeminiModelCatalog.MODEL_HYDROGEN).generateContentStream(promptContent).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val sb = StringBuilder()
                buildDiaryModel(GeminiModelCatalog.MODEL_FLASH_LITE).generateContentStream(promptContent).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val sb = StringBuilder()
                buildDiaryModel(GeminiModelCatalog.MODEL_FLASH_LITE).generateContentStream(promptContent).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
        }

        if (rawJson.isBlank()) error("Модель не вернула распознанные данные со скриншота.")

        val root = JSONObject(rawJson)
        val lessons = buildList {
            val arr = root.optJSONArray("lessons")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val subject = o.optString("subject").trim()
                    if (subject.isBlank()) continue
                    val startMin = parseHhMmToMinutes(o.optString("startTime"), 510 + i * 55)
                    val endMin = parseHhMmToMinutes(o.optString("endTime"), startMin + 45)
                        .coerceAtLeast(startMin + 15)
                        .coerceAtMost(1440)
                    add(
                        Lesson(
                            subject = subject.take(100),
                            dayOfWeek = o.optInt("dayOfWeek", NeoDateUtils.currentDayOfWeekMon1()).coerceIn(1, 7),
                            startMinutes = startMin.coerceIn(0, 1425),
                            endMinutes = endMin,
                            room = o.optString("room").trim().take(40),
                            teacher = o.optString("teacher").trim().take(100),
                            status = "ACTIVE"
                        )
                    )
                }
            }
        }

        val now = System.currentTimeMillis()
        val homework = buildList {
            val arr = root.optJSONArray("homework")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val subject = o.optString("subject").trim()
                    val title = o.optString("title").trim()
                    if (subject.isBlank() || title.isBlank()) continue
                    val daysAhead = o.optInt("daysFromToday", 1).coerceIn(0, 30)
                    add(
                        HomeworkItem(
                            subject = subject.take(100),
                            title = title.take(160),
                            description = "Распознано со скриншота дневника",
                            dueEpochMillis = now + daysAhead * 86_400_000L,
                            completed = false,
                            reminderEnabled = true
                        )
                    )
                }
            }
        }

        return ParsedDiaryImport(
            lessons = lessons,
            homework = homework,
            noteSummary = root.optString("noteSummary").trim()
                .ifBlank { "Распознано уроков: ${lessons.size}, ДЗ: ${homework.size}" }
        )
    }

    suspend fun generateDailyRecommendation(snapshot: NeoAiContextSnapshot): String {
        if (snapshot.profile?.aiDataConsent != true) {
            return "Разрешите NEO AI доступ к вашим данным в настройках, чтобы получать персональные рекомендации по расписанию, ДЗ и задачам."
        }
        val contextBlock = buildContextBlock(snapshot, linkedHomework = null)
        val memoryBlock = NeoMemoryEngine.buildSelectiveMemoryBlock(
            facts = snapshot.memoryFacts,
            userPrompt = "рекомендация на сегодня",
            studyMode = StudyMode.PLANNER,
            memoryEnabled = snapshot.profile.memoryEnabled
        )
        val prompt = buildString {
            appendLine("Сформируй короткую персональную рекомендацию на сегодня (2–3 предложения, без markdown-заголовков) на основе реальных данных пользователя: укажи главный фокус по урокам, ДЗ, ближайшим контрольным или задачам.")
            if (memoryBlock.isNotBlank()) appendLine(memoryBlock)
            appendLine(contextBlock)
        }

        val model = buildGenerativeModel(
            GeminiModelCatalog.MODEL_FLASH_LITE,
            "Ты — NEO AI. Давай краткие, конкретные и доброжелательные советы дня на русском языке."
        )
        return try {
            withTimeout(22_000L) {
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
                sb.toString().trim()
            }.ifBlank { "Сегодня отличный день для системной учёбы — начните с самого срочного задания." }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Daily recommendation failed", e)
            throw e
        }
    }

    private fun parseHhMmToMinutes(raw: String, fallback: Int): Int {
        val m = Regex("(\\d{1,2})[:.](\\d{2})").find(raw) ?: return fallback
        val h = m.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return fallback
        val min = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: return fallback
        return h * 60 + min
    }
}
