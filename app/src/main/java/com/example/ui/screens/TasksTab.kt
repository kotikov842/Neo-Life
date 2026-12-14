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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.NeoDateUtils
import com.example.data.TaskCategory
import com.example.data.TaskItem
import com.example.data.TaskPriority
import com.example.data.TaskRecurrence
import com.example.data.TaskStatus
import com.example.ui.components.NeoEmptyState
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoStatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNeoColors

@Composable
fun TasksTabContent(
    tasks: List<TaskItem>,
    onCreateNew: () -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onCycleStatus: (TaskItem) -> Unit,
    onDeleteTask: (String) -> Unit
) {
    val neo = LocalNeoColors.current
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedStatus by remember { mutableStateOf<String?>(null) }

    val filtered = remember(tasks, search, selectedCategory, selectedStatus) {
        tasks.filter { t ->
            (search.isBlank() || t.title.contains(search, ignoreCase = true) || t.description.contains(search, ignoreCase = true)) &&
                (selectedCategory == null || t.category == selectedCategory) &&
                (selectedStatus == null || t.status == selectedStatus)
        }.sortedWith(
            compareBy<TaskItem> { it.status == TaskStatus.DONE.name }
                .thenByDescending { it.priority == TaskPriority.HIGH.name }
                .thenBy { if (it.dueEpochMillis > 0L) it.dueEpochMillis else Long.MAX_VALUE }
        )
    }

    val doneCount = tasks.count { it.status == TaskStatus.DONE.name }
    val pct = if (tasks.isEmpty()) 0f else doneCount.toFloat() / tasks.size.toFloat()

    LazyColumn(
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NeoGlassCard(modifier = Modifier.padding(horizontal = 20.dp), accentBorder = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Прогресс задач", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "$doneCount / ${tasks.size} (${(pct * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { pct },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Поиск задач...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("tasks_search_input")
            )
        }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("Все категории") }
                    )
                }
                items(TaskCategory.entries) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat.name,
                        onClick = { selectedCategory = if (selectedCategory == cat.name) null else cat.name },
                        label = { Text(cat.labelRu) }
                    )
                }
            }
        }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedStatus == null,
                        onClick = { selectedStatus = null },
                        label = { Text("Любой статус") }
                    )
                }
                items(TaskStatus.entries) { st ->
                    FilterChip(
                        selected = selectedStatus == st.name,
                        onClick = { selectedStatus = if (selectedStatus == st.name) null else st.name },
                        label = { Text(st.labelRu) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                NeoEmptyState(
                    icon = Icons.Filled.CheckCircleOutline,
                    title = if (tasks.isEmpty()) "Задач пока нет" else "Ничего не найдено",
                    description = if (tasks.isEmpty()) "Создайте первую задачу с приоритетом, категорией и сроком." else "Попробуйте изменить фильтры или поисковый запрос.",
                    actionLabel = "Создать задачу",
                    onAction = onCreateNew,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    actionTestTag = "tasks_add_empty"
                )
            }
        } else {
            items(filtered, key = { it.id }) { task ->
                val done = task.status == TaskStatus.DONE.name
                val priority = TaskPriority.fromRaw(task.priority)
                val category = TaskCategory.fromRaw(task.category)
                val recurrence = TaskRecurrence.fromRaw(task.recurrence)

                NeoGlassCard(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { onEditTask(task) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (done) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { onCycleStatus(task) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (done) {
                                Icon(Icons.Filled.Check, contentDescription = "Выполнено", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleMedium,
                                textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None
                            )
                            if (task.description.isNotBlank()) {
                                Text(task.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NeoStatusPill(
                                    text = priority.labelRu,
                                    containerColor = when (priority) {
                                        TaskPriority.HIGH -> neo.dangerContainer
                                        TaskPriority.MEDIUM -> neo.warningContainer
                                        TaskPriority.LOW -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    contentColor = when (priority) {
                                        TaskPriority.HIGH -> neo.danger
                                        TaskPriority.MEDIUM -> neo.warning
                                        TaskPriority.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                NeoStatusPill(
                                    text = category.labelRu,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                                if (recurrence != TaskRecurrence.NONE) {
                                    Icon(Icons.Filled.Repeat, contentDescription = recurrence.labelRu, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (task.dueEpochMillis > 0L) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Срок: ${NeoDateUtils.formatDateRu(task.dueEpochMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { onDeleteTask(task.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Удалить задачу", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    initial: TaskItem,
    onDismiss: () -> Unit,
    onSave: (TaskItem) -> Unit
) {
    var title by remember { mutableStateOf(initial.title) }
    var description by remember { mutableStateOf(initial.description) }
    var category by remember { mutableStateOf(TaskCategory.fromRaw(initial.category)) }
    var priority by remember { mutableStateOf(TaskPriority.fromRaw(initial.priority)) }
    var status by remember { mutableStateOf(TaskStatus.fromRaw(initial.status)) }
    var recurrence by remember { mutableStateOf(TaskRecurrence.fromRaw(initial.recurrence)) }
    var deadlineOption by remember { mutableIntStateOf(if (initial.dueEpochMillis > 0L) 1 else -1) }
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
                text = if (initial.id.isBlank()) "Новая задача" else "Редактировать задачу",
                style = MaterialTheme.typography.headlineMedium
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(160) },
                label = { Text("Название задачи *") },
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

            Text("Категория", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TaskCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.labelRu) }
                    )
                }
            }

            Text("Приоритет", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskPriority.entries.forEach { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { priority = p },
                        label = { Text(p.labelRu) }
                    )
                }
            }

            Text("Статус", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskStatus.entries.forEach { s ->
                    FilterChip(
                        selected = status == s,
                        onClick = { status = s },
                        label = { Text(s.labelRu) }
                    )
                }
            }

            Text("Дедлайн", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-1 to "Без срока", 0 to "Сегодня", 1 to "Завтра", 3 to "Через 3 дня", 7 to "Неделя").forEach { (d, lbl) ->
                    FilterChip(
                        selected = deadlineOption == d,
                        onClick = { deadlineOption = d },
                        label = { Text(lbl) }
                    )
                }
            }

            Text("Повторение", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TaskRecurrence.entries.forEach { rec ->
                    FilterChip(
                        selected = recurrence == rec,
                        onClick = { recurrence = rec },
                        label = { Text(rec.labelRu) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Напоминание", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = reminder, onCheckedChange = { reminder = it })
            }

            Button(
                onClick = {
                    val due = if (deadlineOption < 0) 0L else System.currentTimeMillis() + deadlineOption * 86_400_000L
                    onSave(
                        initial.copy(
                            title = title,
                            description = description,
                            category = category.name,
                            priority = priority.name,
                            status = status.name,
                            dueEpochMillis = due,
                            reminderEnabled = reminder,
                            recurrence = recurrence.name
                        )
                    )
                },
                enabled = title.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_task_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Сохранить задачу")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
