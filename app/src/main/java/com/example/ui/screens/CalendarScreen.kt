package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.CalendarEventItem
import com.example.data.GoalItem
import com.example.data.HomeworkItem
import com.example.data.Lesson
import com.example.data.NeoDateUtils
import com.example.data.TaskCategory
import com.example.data.TaskItem
import com.example.ui.components.NeoEmptyState
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoScreenHeader
import com.example.ui.components.NeoSegmentedTabs
import com.example.ui.components.NeoStatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNeoColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class UnifiedAgendaEntry(
    val key: String,
    val badge: String,
    val title: String,
    val subtitle: String,
    val timeLabel: String,
    val sortKey: Int,
    val eventRef: CalendarEventItem? = null
)

@Composable
fun CalendarScreen(
    lessons: List<Lesson>,
    homework: List<HomeworkItem>,
    tasks: List<TaskItem>,
    goals: List<GoalItem>,
    events: List<CalendarEventItem>,
    openAddEventSignal: Int = 0,
    onOpenAi: () -> Unit,
    onSaveEvent: (CalendarEventItem) -> Unit,
    onDeleteEvent: (String) -> Unit
) {
    val neo = LocalNeoColors.current
    var mode by remember { mutableIntStateOf(0) } // 0=День, 1=Неделя, 2=Месяц
    var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var editingEvent by remember { mutableStateOf<CalendarEventItem?>(null) }
    var showEventSheet by remember { mutableStateOf(false) }

    LaunchedEffect(openAddEventSignal) {
        if (openAddEventSignal > 0) {
            editingEvent = null
            showEventSheet = true
        }
    }

    val monthFormat = remember { SimpleDateFormat("LLLL yyyy", Locale("ru", "RU")) }
    val selectedCal = remember(selectedDateMillis) {
        Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
    }

    fun shiftDate(days: Int) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = selectedDateMillis
            add(Calendar.DAY_OF_YEAR, days)
        }
        selectedDateMillis = cal.timeInMillis
    }

    fun shiftMonth(delta: Int) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = selectedDateMillis
            add(Calendar.MONTH, delta)
        }
        selectedDateMillis = cal.timeInMillis
    }

    fun entriesForDate(dateMillis: Long): List<UnifiedAgendaEntry> {
        val list = mutableListOf<UnifiedAgendaEntry>()
        val dow = NeoDateUtils.dayOfWeekMon1FromMillis(dateMillis)
        lessons.filter { it.dayOfWeek == dow }.forEach { l ->
            list.add(
                UnifiedAgendaEntry(
                    key = "lesson_${l.id}_$dow",
                    badge = if (l.status == "CANCELLED") "Отменён" else "Урок",
                    title = l.subject,
                    subtitle = listOfNotNull(
                        l.room.takeIf { it.isNotBlank() }?.let { "Каб. $it" },
                        l.teacher.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    timeLabel = "${NeoDateUtils.formatMinutes(l.startMinutes)}–${NeoDateUtils.formatMinutes(l.endMinutes)}",
                    sortKey = l.startMinutes
                )
            )
        }
        events.filter { NeoDateUtils.isSameDay(it.startEpochMillis, dateMillis) }.forEach { ev ->
            val cal = Calendar.getInstance().apply { timeInMillis = ev.startEpochMillis }
            val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            list.add(
                UnifiedAgendaEntry(
                    key = "ev_${ev.id}",
                    badge = "Событие",
                    title = ev.title,
                    subtitle = ev.description.ifBlank { TaskCategory.fromRaw(ev.category).labelRu },
                    timeLabel = "${NeoDateUtils.formatTimeRu(ev.startEpochMillis)}–${NeoDateUtils.formatTimeRu(ev.endEpochMillis)}",
                    sortKey = mins,
                    eventRef = ev
                )
            )
        }
        homework.filter { NeoDateUtils.isSameDay(it.dueEpochMillis, dateMillis) }.forEach { hw ->
            list.add(
                UnifiedAgendaEntry(
                    key = "hw_${hw.id}",
                    badge = "ДЗ",
                    title = "${hw.subject}: ${hw.title}",
                    subtitle = if (hw.completed) "Выполнено" else "Дедлайн домашнего задания",
                    timeLabel = "Срок",
                    sortKey = 1400
                )
            )
        }
        tasks.filter { NeoDateUtils.isSameDay(it.dueEpochMillis, dateMillis) }.forEach { t ->
            list.add(
                UnifiedAgendaEntry(
                    key = "task_${t.id}",
                    badge = "Задача",
                    title = t.title,
                    subtitle = TaskCategory.fromRaw(t.category).labelRu,
                    timeLabel = "Дедлайн",
                    sortKey = 1410
                )
            )
        }
        goals.filter { NeoDateUtils.isSameDay(it.targetDateEpochMillis, dateMillis) }.forEach { g ->
            list.add(
                UnifiedAgendaEntry(
                    key = "goal_${g.id}",
                    badge = "Цель",
                    title = g.title,
                    subtitle = "Прогресс ${(g.progressFraction() * 100).toInt()}%",
                    timeLabel = "Цель",
                    sortKey = 1420
                )
            )
        }
        return list.sortedBy { it.sortKey }
    }

    val selectedDayEntries = remember(selectedDateMillis, lessons, homework, tasks, goals, events) {
        entriesForDate(selectedDateMillis)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                NeoScreenHeader(
                    title = "Календарь",
                    subtitle = monthFormat.format(Date(selectedDateMillis)).replaceFirstChar { it.uppercase(Locale("ru", "RU")) },
                    onOpenAi = onOpenAi
                )
            }

            item {
                NeoSegmentedTabs(
                    tabs = listOf("День", "Неделя", "Месяц"),
                    selectedIndex = mode,
                    onSelect = { mode = it },
                    modifier = Modifier.padding(horizontal = 20.dp),
                    testTagPrefix = "calendar_mode"
                )
            }

            // Date navigator card depending on mode
            item {
                NeoGlassCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { if (mode == 2) shiftMonth(-1) else shiftDate(if (mode == 1) -7 else -1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Назад")
                        }
                        Text(
                            text = when (mode) {
                                0 -> NeoDateUtils.formatFullDateHeaderRu(selectedDateMillis)
                                1 -> "Неделя • ${NeoDateUtils.formatDateRu(selectedDateMillis)}"
                                else -> monthFormat.format(Date(selectedDateMillis)).replaceFirstChar { it.uppercase(Locale("ru", "RU")) }
                            },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { if (mode == 2) shiftMonth(1) else shiftDate(if (mode == 1) 7 else 1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Вперёд")
                        }
                    }

                    if (mode == 1) {
                        // Week 7-day strip
                        Spacer(modifier = Modifier.height(10.dp))
                        val weekStart = Calendar.getInstance().apply {
                            timeInMillis = selectedDateMillis
                            val dowMon1 = NeoDateUtils.dayOfWeekMon1FromMillis(timeInMillis)
                            add(Calendar.DAY_OF_YEAR, -(dowMon1 - 1))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            (0..6).forEach { offset ->
                                val dayCal = (weekStart.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
                                val millis = dayCal.timeInMillis
                                val isSelected = NeoDateUtils.isSameDay(millis, selectedDateMillis)
                                val hasAny = entriesForDate(millis).isNotEmpty()
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .clickable { selectedDateMillis = millis }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = NeoDateUtils.dayOfWeekShortRu(offset + 1),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = dayCal.get(Calendar.DAY_OF_MONTH).toString(),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (hasAny) {
                                                    if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                                                } else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                            )
                                    )
                                }
                            }
                        }
                    } else if (mode == 2) {
                        // Month grid
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            (1..7).forEach { d ->
                                Text(
                                    text = NeoDateUtils.dayOfWeekShortRu(d),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val firstOfMonth = (selectedCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                        val leadingBlanks = NeoDateUtils.dayOfWeekMon1FromMillis(firstOfMonth.timeInMillis) - 1
                        val daysInMonth = firstOfMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
                        val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
                        val rows = totalCells / 7

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (r in 0 until rows) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    for (c in 0 until 7) {
                                        val cellIdx = r * 7 + c
                                        val dayNum = cellIdx - leadingBlanks + 1
                                        if (dayNum in 1..daysInMonth) {
                                            val cellCal = (firstOfMonth.clone() as Calendar).apply {
                                                set(Calendar.DAY_OF_MONTH, dayNum)
                                            }
                                            val millis = cellCal.timeInMillis
                                            val isSelected = NeoDateUtils.isSameDay(millis, selectedDateMillis)
                                            val hasItems = entriesForDate(millis).isNotEmpty()
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .padding(2.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                                    )
                                                    .clickable { selectedDateMillis = millis },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(
                                                        text = dayNum.toString(),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                                    )
                                                    if (hasItems) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(4.dp)
                                                                .clip(CircleShape)
                                                                .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Agenda items for selected day
            if (selectedDayEntries.isEmpty()) {
                item {
                    NeoEmptyState(
                        icon = Icons.Filled.CalendarMonth,
                        title = "На этот день планов нет",
                        description = "Добавьте личное событие, урок или дедлайн — всё автоматически отобразится в единой ленте.",
                        actionLabel = "Добавить событие",
                        onAction = {
                            editingEvent = null
                            showEventSheet = true
                        },
                        modifier = Modifier.padding(horizontal = 20.dp),
                        actionTestTag = "calendar_add_empty"
                    )
                }
            } else {
                items(selectedDayEntries, key = { it.key }) { item ->
                    NeoGlassCard(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        onClick = item.eventRef?.let { ev -> { editingEvent = ev; showEventSheet = true } }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    NeoStatusPill(
                                        text = item.badge,
                                        containerColor = when (item.badge) {
                                            "Отменён" -> neo.dangerContainer
                                            "ДЗ", "Цель" -> neo.warningContainer
                                            "Событие" -> neo.infoContainer
                                            else -> MaterialTheme.colorScheme.primaryContainer
                                        },
                                        contentColor = when (item.badge) {
                                            "Отменён" -> neo.danger
                                            "ДЗ", "Цель" -> neo.warning
                                            "Событие" -> neo.info
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                    )
                                    Text(
                                        text = item.timeLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                if (item.subtitle.isNotBlank()) {
                                    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (item.eventRef != null) {
                                IconButton(onClick = { onDeleteEvent(item.eventRef.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Удалить событие", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingEvent = null
                showEventSheet = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 104.dp)
                .testTag("calendar_add_event_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Добавить событие")
        }
    }

    if (showEventSheet) {
        CalendarEventEditorSheet(
            initial = editingEvent ?: CalendarEventItem(
                startEpochMillis = selectedDateMillis,
                endEpochMillis = selectedDateMillis + 3_600_000L
            ),
            baseDateMillis = selectedDateMillis,
            onDismiss = { showEventSheet = false },
            onSave = {
                onSaveEvent(it)
                showEventSheet = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CalendarEventEditorSheet(
    initial: CalendarEventItem,
    baseDateMillis: Long,
    onDismiss: () -> Unit,
    onSave: (CalendarEventItem) -> Unit
) {
    val startCal = remember(initial.startEpochMillis) {
        Calendar.getInstance().apply { timeInMillis = if (initial.startEpochMillis > 0L) initial.startEpochMillis else baseDateMillis }
    }
    var title by remember { mutableStateOf(initial.title) }
    var description by remember { mutableStateOf(initial.description) }
    var category by remember { mutableStateOf(TaskCategory.fromRaw(initial.category)) }
    var startHour by remember { mutableStateOf(startCal.get(Calendar.HOUR_OF_DAY).toString()) }
    var startMin by remember { mutableStateOf(startCal.get(Calendar.MINUTE).toString().padStart(2, '0')) }
    var durationMinutes by remember { mutableIntStateOf(60) }
    var reminder by remember { mutableStateOf(initial.reminderEnabled) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial.id.isBlank()) "Новое событие" else "Редактировать событие",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Дата: ${NeoDateUtils.formatFullDateHeaderRu(baseDateMillis)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(160) },
                label = { Text("Название события *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(1000) },
                label = { Text("Описание") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startHour,
                    onValueChange = { startHour = it.filter(Char::isDigit).take(2) },
                    label = { Text("Час (0–23)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = startMin,
                    onValueChange = { startMin = it.filter(Char::isDigit).take(2) },
                    label = { Text("Минуты") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
            }
            Text("Длительность", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30 to "30 мин", 60 to "1 час", 90 to "1.5 часа", 120 to "2 часа").forEach { (m, lbl) ->
                    FilterChip(
                        selected = durationMinutes == m,
                        onClick = { durationMinutes = m },
                        label = { Text(lbl) }
                    )
                }
            }
            Text("Категория", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TaskCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.labelRu) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Напомнить о событии", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = reminder, onCheckedChange = { reminder = it })
            }
            Button(
                onClick = {
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = baseDateMillis
                        set(Calendar.HOUR_OF_DAY, (startHour.toIntOrNull() ?: 12).coerceIn(0, 23))
                        set(Calendar.MINUTE, (startMin.toIntOrNull() ?: 0).coerceIn(0, 59))
                        set(Calendar.SECOND, 0)
                    }
                    val startMs = cal.timeInMillis
                    onSave(
                        initial.copy(
                            title = title,
                            description = description,
                            startEpochMillis = startMs,
                            endEpochMillis = startMs + durationMinutes * 60_000L,
                            category = category.name,
                            reminderEnabled = reminder
                        )
                    )
                },
                enabled = title.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_event_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Сохранить событие")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
