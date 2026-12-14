package com.example.data

import androidx.annotation.Keep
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

@Keep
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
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
@IgnoreExtraProperties
data class NoteItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = "Личное",
    val colorTag: String = NoteColorTag.EMERALD.name,
    val pinned: Boolean = false,
    val checklistLines: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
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

// --- Date & Time Utilities (API 24+ safe) ---

object NeoDateUtils {
    private val ruLocale = Locale("ru", "RU")

    fun todayKey(): String = dateKeyFromMillis(System.currentTimeMillis())

    fun dateKeyFromMillis(millis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Date(millis))
    }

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

    fun formatDateRu(millis: Long): String {
        if (millis <= 0L) return "Без срока"
        val fmt = SimpleDateFormat("d MMM", ruLocale)
        return fmt.format(Date(millis))
    }

    fun formatFullDateHeaderRu(millis: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("EEEE, d MMMM", ruLocale)
        return fmt.format(Date(millis)).replaceFirstChar { it.uppercase(ruLocale) }
    }

    fun formatDateTimeRu(millis: Long): String {
        if (millis <= 0L) return "Без срока"
        val fmt = SimpleDateFormat("d MMM, HH:mm", ruLocale)
        return fmt.format(Date(millis))
    }

    fun formatTimeRu(millis: Long): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        return fmt.format(Date(millis))
    }

    fun currentMinutesOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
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
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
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
