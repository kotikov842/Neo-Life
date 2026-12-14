package com.example.data

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class TaskCategory(val labelRu: String) {
    STUDY("Учёба"),
    PERSONAL("Личное"),
    PROJECTS("Работа над проектами"),
    HEALTH("Здоровый образ жизни"),
    OTHER("Другое");

    companion object {
        fun fromRaw(raw: String?): TaskCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class TaskPriority(val labelRu: String) {
    LOW("Низкий"),
    MEDIUM("Средний"),
    HIGH("Высокий");

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class TaskStatus(val labelRu: String) {
    TODO("К выполнению"),
    IN_PROGRESS("В процессе"),
    DONE("Выполнено");

    companion object {
        fun fromRaw(raw: String?): TaskStatus =
            entries.firstOrNull { it.name == raw } ?: TODO
    }
}

enum class TaskRecurrence(val labelRu: String) {
    NONE("Без повтора"),
    DAILY("Ежедневно"),
    WEEKDAYS("По будням"),
    WEEKLY("Еженедельно");

    companion object {
        fun fromRaw(raw: String?): TaskRecurrence =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class NoteColorTag(val labelRu: String) {
    EMERALD("Изумруд"),
    MINT("Мята"),
    AMBER("Янтарь"),
    CORAL("Коралл"),
    SLATE("Графит"),
    CYAN("Небо");

    companion object {
        fun fromRaw(raw: String?): NoteColorTag =
            entries.firstOrNull { it.name == raw } ?: EMERALD
    }
}

enum class ThemeMode(val labelRu: String) {
    GRAPHITE("Графит NEO"),
    AMOLED("Глубокий AMOLED"),
    LIGHT("Светлая мягкая");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: GRAPHITE
    }
}

enum class UiDensity(val labelRu: String) {
    COMFORTABLE("Комфортный One UI"),
    COMPACT("Компактный");

    companion object {
        fun fromRaw(raw: String?): UiDensity =
            entries.firstOrNull { it.name == raw } ?: COMFORTABLE
    }
}

enum class AiStyle(val labelRu: String) {
    BALANCED("Сбалансированный"),
    CONCISE("Краткий"),
    DETAILED("Подробный");

    companion object {
        fun fromRaw(raw: String?): AiStyle =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

enum class StudyMode(val labelRu: String, val shortLabelRu: String, val descriptionRu: String) {
    GENERAL("Свободный", "Обычный", "Универсальный персональный ассистент NEO AI"),
    TEACHER("Учитель", "Учитель", "Понятно объясняет темы, приводит примеры и проверяет понимание"),
    SOLVER("Решатель", "Решатель", "Строгий пошаговый разбор математических, физических и логических задач"),
    HOMEWORK("Домашка", "Домашка", "Помогает с домашними заданиями по предмету и дедлайну"),
    EXAM_PREP("Контрольная", "КР / Тест", "Готовит шпаргалки, тренировочные вопросы и план повторения к контрольной"),
    PLANNER("Планировщик", "План", "Составляет реалистичный план дня и учёбы на основе вашего расписания");

    companion object {
        fun fromRaw(raw: String?): StudyMode =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class HomeworkAgentMode(val labelRu: String, val descriptionRu: String) {
    HINTS("Подсказки", "Наводящие шаги без раскрытия готового ответа"),
    EXPLAIN("Объяснение", "Разбор теории, правил и логики задания"),
    STEP_BY_STEP("Пошагово", "Детальное решение по шагам с проверкой"),
    FULL_SOLUTION("Полный ответ", "Готовый структурированный вариант решения");

    companion object {
        fun fromRaw(raw: String?): HomeworkAgentMode =
            entries.firstOrNull { it.name == raw } ?: STEP_BY_STEP
    }
}

enum class MemoryCategory(val labelRu: String) {
    PROFILE("Профиль"),
    INTERESTS("Интересы"),
    GOALS("Цели"),
    PROJECTS("Проекты"),
    LEARNING_PREFS("Стиль обучения"),
    COMMUNICATION_PREFS("Стиль общения"),
    USEFUL_CONTEXT("Полезный контекст");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name == raw } ?: USEFUL_CONTEXT
    }
}

enum class ExamType(val labelRu: String) {
    TEST("Контрольная"),
    QUIZ("Самостоятельная"),
    EXAM("Экзамен"),
    PROJECT("Проект");

    companion object {
        fun fromRaw(raw: String?): ExamType =
            entries.firstOrNull { it.name == raw } ?: TEST
    }
}

@Keep
@Immutable
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "",
    val gradeOrRole: String = "",
    val avatarUri: String = "",
    val onboardingCompleted: Boolean = false,
    val preferredCategories: List<String> = listOf("STUDY", "PERSONAL", "HEALTH"),
    val aiDataConsent: Boolean = false,
    val aiStyle: String = AiStyle.BALANCED.name,
    val themeMode: String = ThemeMode.GRAPHITE.name,
    val uiDensity: String = UiDensity.COMFORTABLE.name,
    val notifyLessons: Boolean = true,
    val notifyHomework: Boolean = true,
    val notifyDeadlines: Boolean = true,
    val notifyEvents: Boolean = true,
    val notifyHabits: Boolean = true,
    val notifyTasks: Boolean = true,
    val reminderLeadMinutes: Int = 15,
    val autoModelRouting: Boolean = true,
    val manualModelId: String = "gemini-4-hydrogen",
    val defaultModelId: String = "gemini-4-hydrogen",
    val complexModelId: String = "gemini-4-hydrogen",
    val homeworkModelId: String = "gemini-4-hydrogen",
    val visionModelId: String = "gemini-4-hydrogen",
    val memoryEnabled: Boolean = true,
    val activeStudyMode: String = StudyMode.GENERAL.name,
    val includeGradesInAi: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class Lesson(
    @DocumentId val id: String = "",
    val subject: String = "",
    val dayOfWeek: Int = 1,
    val startMinutes: Int = 510,
    val endMinutes: Int = 555,
    val room: String = "",
    val teacher: String = "",
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class HomeworkItem(
    @DocumentId val id: String = "",
    val subject: String = "",
    val title: String = "",
    val description: String = "",
    val dueEpochMillis: Long = 0L,
    val completed: Boolean = false,
    val reminderEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class ExamItem(
    @DocumentId val id: String = "",
    val subject: String = "",
    val title: String = "",
    val examType: String = ExamType.TEST.name,
    val dateEpochMillis: Long = 0L,
    val room: String = "",
    val notes: String = "",
    val prepCompleted: Boolean = false,
    val reminderEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class GradeItem(
    @DocumentId val id: String = "",
    val subject: String = "",
    val score: Double = 5.0,
    val maxScore: Double = 5.0,
    val weight: Double = 1.0,
    val note: String = "",
    val dateEpochMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = TaskCategory.STUDY.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val status: String = TaskStatus.TODO.name,
    val dueEpochMillis: Long = 0L,
    val reminderEnabled: Boolean = false,
    val recurrence: String = TaskRecurrence.NONE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class HabitItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val targetDaysPerWeek: Int = 7,
    val reminderMinutes: Int = -1,
    val completedDates: List<String> = emptyList(),
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class NoteItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = "Личное",
    val colorTag: String = NoteColorTag.EMERALD.name,
    val pinned: Boolean = false,
    val checklistLines: List<String> = emptyList(),
    val linkedHomeworkId: String = "",
    val linkedSubject: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class GoalItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = TaskCategory.PERSONAL.name,
    val targetDateEpochMillis: Long = 0L,
    val milestoneLines: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun progressFraction(): Float {
        if (milestoneLines.isEmpty()) return 0f
        val done = milestoneLines.count { it.startsWith("1|") }
        return done.toFloat() / milestoneLines.size.toFloat()
    }
}

@Keep
@Immutable
@IgnoreExtraProperties
data class CalendarEventItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val startEpochMillis: Long = 0L,
    val endEpochMillis: Long = 0L,
    val category: String = TaskCategory.PERSONAL.name,
    val reminderEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class AiConversation(
    @DocumentId val id: String = "",
    val title: String = "Новый диалог",
    val studyMode: String = StudyMode.GENERAL.name,
    val linkedHomeworkId: String = "",
    val lastModelId: String = "gemini-4-hydrogen",
    val preview: String = "",
    val messageCount: Int = 0,
    val lastActivityMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class AiStoredMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val text: String = "",
    val modelId: String = "",
    val studyMode: String = StudyMode.GENERAL.name,
    val attachmentSummary: String = "",
    val clientTimestampMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class MemoryFact(
    @DocumentId val id: String = "",
    val category: String = MemoryCategory.USEFUL_CONTEXT.name,
    val content: String = "",
    val source: String = "dialog",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class MemoryLogItem(
    @DocumentId val id: String = "",
    val action: String = "added",
    val summary: String = "",
    val timestampMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Immutable
data class PendingMemoryProposal(
    val id: String,
    val category: MemoryCategory,
    val content: String,
    val source: String = "dialog"
)

@Immutable
data class CheckLine(val checked: Boolean, val text: String)

fun parseCheckLine(raw: String): CheckLine {
    return when {
        raw.startsWith("1|") -> CheckLine(true, raw.drop(2))
        raw.startsWith("0|") -> CheckLine(false, raw.drop(2))
        else -> CheckLine(false, raw)
    }
}

fun encodeCheckLine(checked: Boolean, text: String): String =
    "${if (checked) "1" else "0"}|${text.trim()}"

// --- Date & Time Utilities (API 24+ safe, ThreadLocal cached formatters for 120 Hz) ---

object NeoDateUtils {
    private val ruLocale = Locale("ru", "RU")

    private val isoDateFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }
    private val shortDateRuFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("d MMM", ruLocale)
    }
    private val fullDateHeaderRuFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("EEEE, d MMMM", ruLocale)
    }
    private val dateTimeRuFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("d MMM, HH:mm", ruLocale)
    }
    private val timeFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm", Locale.US)
    }

    fun todayKey(): String = dateKeyFromMillis(System.currentTimeMillis())

    fun dateKeyFromMillis(millis: Long): String =
        isoDateFmt.get()!!.format(Date(millis))

    fun currentDayOfWeekMon1(): Int {
        val cal = Calendar.getInstance()
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            else -> 7
        }
    }

    fun dayOfWeekMon1FromMillis(millis: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            else -> 7
        }
    }

    fun dayOfWeekShortRu(dayMon1: Int): String = when (dayMon1) {
        1 -> "Пн"
        2 -> "Вт"
        3 -> "Ср"
        4 -> "Чт"
        5 -> "Пт"
        6 -> "Сб"
        else -> "Вс"
    }

    fun dayOfWeekFullRu(dayMon1: Int): String = when (dayMon1) {
        1 -> "Понедельник"
        2 -> "Вторник"
        3 -> "Среда"
        4 -> "Четверг"
        5 -> "Пятница"
        6 -> "Суббота"
        else -> "Воскресенье"
    }

    fun formatMinutes(minutes: Int): String {
        if (minutes < 0) return "—"
        val h = (minutes / 60).coerceIn(0, 23)
        val m = (minutes % 60).coerceIn(0, 59)
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun formatCountdownSeconds(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val mins = (clamped % 3600) / 60
        val secs = clamped % 60
        return if (hours > 0) {
            String.format(Locale.US, "%dч %02dм %02dс", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatDateRu(millis: Long): String {
        if (millis <= 0L) return "Без срока"
        return shortDateRuFmt.get()!!.format(Date(millis))
    }

    fun formatFullDateHeaderRu(millis: Long = System.currentTimeMillis()): String {
        return fullDateHeaderRuFmt.get()!!.format(Date(millis)).replaceFirstChar { it.uppercase(ruLocale) }
    }

    fun formatDateTimeRu(millis: Long): String {
        if (millis <= 0L) return "Без срока"
        return dateTimeRuFmt.get()!!.format(Date(millis))
    }

    fun formatTimeRu(millis: Long): String =
        timeFmt.get()!!.format(Date(millis))

    fun currentMinutesOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun currentSecondsOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 3600 +
            cal.get(Calendar.MINUTE) * 60 +
            cal.get(Calendar.SECOND)
    }

    fun greetingRu(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..11 -> "Доброе утро"
            in 12..17 -> "Добрый день"
            in 18..22 -> "Добрый вечер"
            else -> "Доброй ночи"
        }
    }

    fun last7DateKeys(): List<Pair<String, String>> {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        return (0..6).map {
            val key = dateKeyFromMillis(cal.timeInMillis)
            val label = dayOfWeekShortRu(dayOfWeekMon1FromMillis(cal.timeInMillis))
            cal.add(Calendar.DAY_OF_YEAR, 1)
            key to label
        }
    }

    fun computeStreaks(dates: List<String>): Pair<Int, Int> {
        if (dates.isEmpty()) return 0 to 0
        val distinct = dates.distinct().sorted()
        val fmt = isoDateFmt.get()!!
        var best = 1
        var run = 1
        for (i in 1 until distinct.size) {
            val prev = fmt.parse(distinct[i - 1])?.time ?: continue
            val curr = fmt.parse(distinct[i])?.time ?: continue
            val diffDays = ((curr - prev) / 86_400_000L).toInt()
            if (diffDays == 1) {
                run += 1
                if (run > best) best = run
            } else if (diffDays > 1) {
                run = 1
            }
        }
        val today = todayKey()
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterday = dateKeyFromMillis(cal.timeInMillis)
        var current = 0
        if (distinct.contains(today) || distinct.contains(yesterday)) {
            val checkCal = Calendar.getInstance()
            if (!distinct.contains(today)) {
                checkCal.add(Calendar.DAY_OF_YEAR, -1)
            }
            while (distinct.contains(dateKeyFromMillis(checkCal.timeInMillis))) {
                current += 1
                checkCal.add(Calendar.DAY_OF_YEAR, -1)
            }
        }
        return current to maxOf(best, current)
    }

    fun isSameDay(aMillis: Long, bMillis: Long): Boolean {
        if (aMillis <= 0L || bMillis <= 0L) return false
        return dateKeyFromMillis(aMillis) == dateKeyFromMillis(bMillis)
    }
}
