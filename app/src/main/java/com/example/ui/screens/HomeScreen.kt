package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CalendarEventItem
import com.example.data.ExamItem
import com.example.data.ExamType
import com.example.data.GoalItem
import com.example.data.HabitItem
import com.example.data.HomeworkItem
import com.example.data.Lesson
import com.example.data.NeoDateUtils
import com.example.data.TaskItem
import com.example.data.TaskStatus
import com.example.data.UserProfile
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoScreenHeader
import com.example.ui.components.NeoSectionHeader
import com.example.ui.components.NeoStatusPill
import com.example.ui.components.SmartSchoolLiveBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNeoColors
import com.example.ui.theme.LocalNeoSpacing
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    profile: UserProfile,
    lessons: List<Lesson>,
    homework: List<HomeworkItem>,
    exams: List<ExamItem>,
    tasks: List<TaskItem>,
    habits: List<HabitItem>,
    goals: List<GoalItem>,
    events: List<CalendarEventItem>,
    dailyAiRec: String?,
    dailyRecLoading: Boolean,
    dailyRecError: String?,
    onRefreshAiRec: () -> Unit,
    onOpenAi: () -> Unit,
    onNavigateSchool: () -> Unit,
    onNavigateTasksHub: (Int) -> Unit,
    onNavigateCalendar: () -> Unit,
    onToggleHomework: (HomeworkItem) -> Unit,
    onToggleTask: (TaskItem) -> Unit,
    onToggleHabitToday: (HabitItem) -> Unit,
    onQuickAddTask: () -> Unit,
    onQuickAddHomework: () -> Unit,
    onQuickAddNote: () -> Unit,
    onQuickAddEvent: () -> Unit
) {
    val neo = LocalNeoColors.current
    val spacing = LocalNeoSpacing.current

    val initialNowMillis = remember { System.currentTimeMillis() }
    val todayMon1 = remember { NeoDateUtils.currentDayOfWeekMon1() }
    val todayKey = remember { NeoDateUtils.todayKey() }
    val nowMinutes = remember { NeoDateUtils.currentMinutesOfDay() }

    val lessonsToday = remember(lessons, todayMon1) {
        lessons.filter { it.dayOfWeek == todayMon1 }.sortedBy { it.startMinutes }
    }
    val activeHomework = remember(homework) {
        homework.filter { !it.completed }.sortedBy { if (it.dueEpochMillis > 0L) it.dueEpochMillis else Long.MAX_VALUE }
    }
    val upcomingExams = remember(exams, initialNowMillis) {
        exams.filter { !it.prepCompleted && it.dateEpochMillis >= initialNowMillis - 86_400_000L }
            .sortedBy { it.dateEpochMillis }
    }
    val pendingTasks = remember(tasks) {
        tasks.filter { it.status != TaskStatus.DONE.name }.sortedByDescending { it.priority == "HIGH" }
    }
    val upcomingEvents = remember(events, initialNowMillis) {
        events.filter { it.endEpochMillis >= initialNowMillis }.sortedBy { it.startEpochMillis }
    }
    val doneTasksCount = remember(tasks) { tasks.count { it.status == TaskStatus.DONE.name } }
    val doneHabitsToday = remember(habits, todayKey) { habits.count { it.completedDates.contains(todayKey) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
    ) {
        // Header with Greeting & NEO AI Entry
        item(key = "home_header", contentType = "header") {
            NeoScreenHeader(
                title = "${NeoDateUtils.greetingRu()}, ${profile.displayName.ifBlank { "NEO" }}",
                subtitle = NeoDateUtils.formatFullDateHeaderRu(initialNowMillis),
                onOpenAi = onOpenAi
            )
        }

        // Time Widget & Day Overview Card (clock ticks ONLY inside leaf composable)
        item(key = "home_overview", contentType = "overview") {
            NeoGlassCard(
                modifier = Modifier.padding(horizontal = 20.dp),
                accentBorder = true
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        HomeLiveClockText()
                        Text(
                            text = profile.gradeOrRole.ifBlank { "Персональный центр дня" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        NeoStatusPill(
                            text = "Уроков: ${lessonsToday.size}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Задачи: $doneTasksCount/${tasks.size} • Привычки: $doneHabitsToday/${habits.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Isolated Live Smart School Timer Banner
        if (lessonsToday.isNotEmpty()) {
            item(key = "home_school_live", contentType = "live_school") {
                SmartSchoolLiveBanner(
                    lessons = lessons,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = onNavigateSchool
                )
            }
        }

        // Upcoming Exams quick alert
        if (upcomingExams.isNotEmpty()) {
            item(key = "home_exams", contentType = "exams") {
                val nearest = upcomingExams.first()
                NeoGlassCard(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = onNavigateSchool
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ближайшая ${ExamType.fromRaw(nearest.examType).labelRu.lowercase()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = neo.warning
                            )
                            Text(
                                text = "${nearest.subject}: ${nearest.title}",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        NeoStatusPill(
                            text = NeoDateUtils.formatDateRu(nearest.dateEpochMillis),
                            containerColor = neo.warningContainer,
                            contentColor = neo.warning
                        )
                    }
                }
            }
        }

        // Quick Actions Strip
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    QuickActionPill(Icons.Filled.AddTask, "Задача", "quick_add_task", onQuickAddTask)
                }
                item {
                    QuickActionPill(Icons.Filled.MenuBook, "ДЗ", "quick_add_hw", onQuickAddHomework)
                }
                item {
                    QuickActionPill(Icons.Filled.EditNote, "Заметка", "quick_add_note", onQuickAddNote)
                }
                item {
                    QuickActionPill(Icons.Filled.Event, "Событие", "quick_add_event", onQuickAddEvent)
                }
            }
        }

        // Personal AI Recommendation Card
        item {
            NeoGlassCard(
                modifier = Modifier.padding(horizontal = 20.dp),
                aiAccent = true,
                onClick = onOpenAi
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "NEO AI",
                            tint = neo.aiAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Рекомендация NEO AI",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onRefreshAiRec,
                        modifier = Modifier.testTag("home_refresh_ai_btn")
                    ) {
                        if (dailyRecLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = neo.aiAccent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Обновить рекомендацию AI",
                                tint = neo.aiAccent
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        dailyAiRec != null -> dailyAiRec
                        dailyRecError != null -> dailyRecError
                        !profile.aiDataConsent -> "Нажмите, чтобы открыть NEO AI. Для персонального анализа расписания и задач включите доступ к данным в NEO AI или Профиле."
                        else -> "Нажмите обновить, чтобы NEO AI проанализировал ваш день и предложил оптимальный план."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Today's School Schedule
        item {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSectionHeader(
                    title = "Расписание на сегодня",
                    actionLabel = "Все уроки",
                    onActionClick = onNavigateSchool
                )
                if (lessonsToday.isEmpty()) {
                    NeoGlassCard(onClick = onNavigateSchool) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "На сегодня уроки не добавлены. Нажмите, чтобы заполнить расписание.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    lessonsToday.take(4).forEach { lesson ->
                        val isNow = lesson.status != "CANCELLED" &&
                            nowMinutes in lesson.startMinutes..lesson.endMinutes
                        NeoGlassCard(
                            accentBorder = isNow,
                            onClick = onNavigateSchool
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = lesson.subject,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = buildString {
                                            append("${NeoDateUtils.formatMinutes(lesson.startMinutes)}–${NeoDateUtils.formatMinutes(lesson.endMinutes)}")
                                            if (lesson.room.isNotBlank()) append(" • Каб. ${lesson.room}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                when {
                                    lesson.status == "CANCELLED" -> NeoStatusPill(
                                        "Отменён",
                                        neo.dangerContainer,
                                        neo.danger
                                    )
                                    isNow -> NeoStatusPill(
                                        "Сейчас",
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Upcoming Events
        if (upcomingEvents.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoSectionHeader(
                        title = "Ближайшие события",
                        actionLabel = "Календарь",
                        onActionClick = onNavigateCalendar
                    )
                    upcomingEvents.take(3).forEach { ev ->
                        NeoGlassCard(onClick = onNavigateCalendar) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ev.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = NeoDateUtils.formatDateTimeRu(ev.startEpochMillis),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Icon(
                                    Icons.Filled.Event,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Homework Summary
        item {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSectionHeader(
                    title = "Домашние задания",
                    actionLabel = "Открыть",
                    onActionClick = onNavigateSchool
                )
                if (activeHomework.isEmpty()) {
                    NeoGlassCard(onClick = onQuickAddHomework) {
                        Text(
                            text = "Нет активных домашних заданий. Нажмите, чтобы добавить.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    activeHomework.take(3).forEach { hw ->
                        NeoGlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = hw.subject,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = hw.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Срок: ${NeoDateUtils.formatDateRu(hw.dueEpochMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { onToggleHomework(hw) }
                                        .padding(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Выполнить ДЗ",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Tasks Summary
        item {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSectionHeader(
                    title = "Задачи",
                    actionLabel = "Все задачи",
                    onActionClick = { onNavigateTasksHub(0) }
                )
                if (pendingTasks.isEmpty()) {
                    NeoGlassCard(onClick = onQuickAddTask) {
                        Text(
                            text = "Список задач пуст. Добавьте первую задачу, чтобы спланировать день.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    pendingTasks.take(4).forEach { task ->
                        val done = task.status == TaskStatus.DONE.name
                        NeoGlassCard(onClick = { onToggleTask(task) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (done) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (done) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Выполнено",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    if (task.dueEpochMillis > 0L) {
                                        Text(
                                            text = NeoDateUtils.formatDateRu(task.dueEpochMillis),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Habits Today
        item {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSectionHeader(
                    title = "Привычки на сегодня",
                    actionLabel = "Трекер",
                    onActionClick = { onNavigateTasksHub(1) }
                )
                if (habits.isEmpty()) {
                    NeoGlassCard(onClick = { onNavigateTasksHub(1) }) {
                        Text(
                            text = "Привычки пока не добавлены. Настройте регулярные ритуалы в трекере.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(habits, key = { it.id }) { habit ->
                            val done = habit.completedDates.contains(todayKey)
                            NeoGlassCard(
                                modifier = Modifier.width(176.dp),
                                accentBorder = done,
                                onClick = { onToggleHabitToday(habit) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NeoStatusPill(
                                        text = "Серия: ${habit.currentStreak}",
                                        containerColor = if (done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Отметить привычку",
                                        tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = habit.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Goals Progress
        item {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSectionHeader(
                    title = "Прогресс целей",
                    actionLabel = "Все цели",
                    onActionClick = { onNavigateTasksHub(3) }
                )
                if (goals.isEmpty()) {
                    NeoGlassCard(onClick = { onNavigateTasksHub(3) }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Поставьте долгосрочную цель и разбейте её на понятные этапы.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    goals.take(2).forEach { goal ->
                        val frac = goal.progressFraction()
                        NeoGlassCard(onClick = { onNavigateTasksHub(3) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = goal.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${(frac * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeLiveClockText() {
    var timeStr by remember { mutableStateOf(NeoDateUtils.formatTimeRu(System.currentTimeMillis())) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            val updated = NeoDateUtils.formatTimeRu(System.currentTimeMillis())
            if (updated != timeStr) timeStr = updated
        }
    }
    Text(
        text = timeStr,
        style = MaterialTheme.typography.displayLarge.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontFeatureSettings = "tnum"
        ),
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    NeoGlassCard(
        modifier = Modifier.testTag(tag),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
