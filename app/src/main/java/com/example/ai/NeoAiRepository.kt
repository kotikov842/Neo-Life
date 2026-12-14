package com.example.ai

import android.util.Log
import com.example.data.AiStyle
import com.example.data.CalendarEventItem
import com.example.data.GoalItem
import com.example.data.HabitItem
import com.example.data.HomeworkItem
import com.example.data.Lesson
import com.example.data.NeoDateUtils
import com.example.data.TaskItem
import com.example.data.TaskStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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

private const val TAG = "NeoAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

data class NeoChatMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class NeoContextSnapshot(
    val userName: String,
    val lessonsToday: List<Lesson>,
    val activeHomework: List<HomeworkItem>,
    val activeTasks: List<TaskItem>,
    val habits: List<HabitItem>,
    val goals: List<GoalItem>,
    val upcomingEvents: List<CalendarEventItem>
)

class NeoAiRepository {

    private fun systemPromptFor(style: AiStyle): Content {
        val styleRule = when (style) {
            AiStyle.CONCISE -> "Отвечай кратко, по делу, структурированными списками без воды."
            AiStyle.DETAILED -> "Давай развёрнутые, глубокие и практичные рекомендации с пошаговым планом."
            AiStyle.BALANCED -> "Отвечай ясно, структурированно и доброжелательно."
        }
        return content {
            text(
                "Ты — NEO AI, персональный интеллектуальный ассистент внутри мобильной системы NEO LIFE. " +
                    "Всегда отвечай на русском языке. Помогай пользователю с планированием дня, школьным расписанием, " +
                    "домашними заданиями, задачами, привычками, целями и личной продуктивностью. " +
                    "$styleRule " +
                    "Используй только переданный контекст, если пользователь разрешил доступ к данным; " +
                    "никогда не выдумывай уроки, оценки или дедлайны, которых нет в контексте."
            )
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel, style: AiStyle): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPromptFor(style)
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        style: AiStyle,
        block: suspend (GenerativeModel) -> T
    ): T {
        val primary = createModel("gemini-4-hydrogen", ThinkingLevel.LOW, style)
        val fallback = createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, style)
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun buildUserContextSummary(snapshot: NeoContextSnapshot): String {
        val today = NeoDateUtils.todayKey()
        val sb = StringBuilder()
        sb.appendLine("Контекст данных NEO LIFE пользователя ${snapshot.userName.ifBlank { "Пользователь" }}:")
        sb.appendLine("Сегодня: ${NeoDateUtils.formatFullDateHeaderRu()} ($today).")
        if (snapshot.lessonsToday.isNotEmpty()) {
            sb.appendLine("Уроки сегодня:")
            snapshot.lessonsToday.sortedBy { it.startMinutes }.forEach { l ->
                sb.appendLine("- ${NeoDateUtils.formatMinutes(l.startMinutes)}–${NeoDateUtils.formatMinutes(l.endMinutes)} ${l.subject} (каб. ${l.room.ifBlank { "—" }}, статус: ${l.status})")
            }
        } else {
            sb.appendLine("Уроки сегодня: не добавлены.")
        }
        val pendingHw = snapshot.activeHomework.filter { !it.completed }.take(8)
        if (pendingHw.isNotEmpty()) {
            sb.appendLine("Актуальные домашние задания:")
            pendingHw.forEach { hw ->
                sb.appendLine("- [${hw.subject}] ${hw.title} (срок: ${NeoDateUtils.formatDateRu(hw.dueEpochMillis)})")
            }
        }
        val pendingTasks = snapshot.activeTasks.filter { it.status != TaskStatus.DONE.name }.take(10)
        if (pendingTasks.isNotEmpty()) {
            sb.appendLine("Активные задачи:")
            pendingTasks.forEach { t ->
                sb.appendLine("- ${t.title} [приоритет: ${t.priority}, категория: ${t.category}, срок: ${NeoDateUtils.formatDateRu(t.dueEpochMillis)}]")
            }
        }
        if (snapshot.habits.isNotEmpty()) {
            sb.appendLine("Привычки:")
            snapshot.habits.take(8).forEach { h ->
                val doneToday = if (h.completedDates.contains(today)) "выполнена сегодня" else "ещё не отмечена"
                sb.appendLine("- ${h.title} (серия: ${h.currentStreak}, $doneToday)")
            }
        }
        if (snapshot.goals.isNotEmpty()) {
            sb.appendLine("Цели:")
            snapshot.goals.take(6).forEach { g ->
                val pct = (g.progressFraction() * 100).toInt()
                sb.appendLine("- ${g.title} (прогресс: $pct%, срок: ${NeoDateUtils.formatDateRu(g.targetDateEpochMillis)})")
            }
        }
        if (snapshot.upcomingEvents.isNotEmpty()) {
            sb.appendLine("Ближайшие события:")
            snapshot.upcomingEvents.take(6).forEach { e ->
                sb.appendLine("- ${e.title} (${NeoDateUtils.formatDateTimeRu(e.startEpochMillis)})")
            }
        }
        return sb.toString()
    }

    suspend fun sendMessageStream(
        history: List<NeoChatMessage>,
        userMessage: String,
        style: AiStyle,
        contextSnapshot: NeoContextSnapshot?,
        onChunk: (String) -> Unit
    ): String {
        val chatHistory = history.takeLast(12).map { msg ->
            content(if (msg.fromUser) "user" else "model") { text(msg.text) }
        }
        val promptWithOptionalContext = if (contextSnapshot != null) {
            "${buildUserContextSummary(contextSnapshot)}\n\nЗапрос пользователя: $userMessage"
        } else {
            userMessage
        }

        return runWithFallback(style) { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(promptWithOptionalContext).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun generateDailyRecommendation(
        style: AiStyle,
        contextSnapshot: NeoContextSnapshot
    ): String {
        val prompt = "${buildUserContextSummary(contextSnapshot)}\n\n" +
            "Сформируй короткую (2-3 предложения) персональную рекомендацию на сегодня: на чём сфокусироваться в первую очередь."
        return runWithFallback(style) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }
    }
}
