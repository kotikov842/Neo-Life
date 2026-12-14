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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.HabitItem
import com.example.data.NeoDateUtils
import com.example.ui.components.NeoEmptyState
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoStatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNeoColors

@Composable
fun HabitsTabContent(
    habits: List<HabitItem>,
    onCreateNew: () -> Unit,
    onEditHabit: (HabitItem) -> Unit,
    onToggleHabitDate: (HabitItem, String) -> Unit,
    onDeleteHabit: (String) -> Unit
) {
    val neo = LocalNeoColors.current
    val last7 = remember { NeoDateUtils.last7DateKeys() }
    val todayKey = remember { NeoDateUtils.todayKey() }
    val doneToday = habits.count { it.completedDates.contains(todayKey) }
    val bestOverall = habits.maxOfOrNull { it.bestStreak } ?: 0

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
                    Column {
                        Text("Сегодня выполнено", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "$doneToday из ${habits.size}",
                            style = MaterialTheme.typography.headlineLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Лучшая серия", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "$bestOverall дн.",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (habits.isEmpty()) {
            item {
                NeoEmptyState(
                    icon = Icons.Filled.LocalFireDepartment,
                    title = "Привычки ещё не созданы",
                    description = "Добавьте ежедневные привычки — отмечайте выполнение, растите серии и следите за недельным прогрессом.",
                    actionLabel = "Добавить привычку",
                    onAction = onCreateNew,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    actionTestTag = "habits_add_empty"
                )
            }
        } else {
            items(habits, key = { it.id }) { habit ->
                val weekDoneCount = last7.count { (key, _) -> habit.completedDates.contains(key) }
                NeoGlassCard(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { onEditHabit(habit) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(habit.title, style = MaterialTheme.typography.titleLarge)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "$weekDoneCount / ${habit.targetDaysPerWeek} за 7 дней • Серия: ${habit.currentStreak} (рекорд ${habit.bestStreak})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (habit.reminderMinutes >= 0) {
                            NeoStatusPill(
                                text = NeoDateUtils.formatMinutes(habit.reminderMinutes),
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteHabit(habit.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Удалить привычку", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 7-day interactive completion strip (inspired by reference 4)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        last7.forEach { (dateKey, dayLabel) ->
                            val isDone = habit.completedDates.contains(dateKey)
                            val isToday = dateKey == todayKey
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isDone -> MaterialTheme.colorScheme.primary
                                                !isToday -> neo.dangerContainer.copy(alpha = 0.7f)
                                                else -> MaterialTheme.colorScheme.surfaceVariant
                                            }
                                        )
                                        .clickable { onToggleHabitDate(habit, dateKey) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        isDone -> Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Выполнено",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        !isToday -> Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Пропуск",
                                            tint = neo.danger,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = dayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitEditorSheet(
    initial: HabitItem,
    onDismiss: () -> Unit,
    onSave: (HabitItem) -> Unit
) {
    var title by remember { mutableStateOf(initial.title) }
    var targetDays by remember { mutableIntStateOf(initial.targetDaysPerWeek) }
    var reminderMinutes by remember { mutableIntStateOf(initial.reminderMinutes) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial.id.isBlank()) "Новая привычка" else "Редактировать привычку",
                style = MaterialTheme.typography.headlineMedium
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                label = { Text("Название привычки *") },
                placeholder = { Text("Например: Читать 20 минут") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Text("Цель в неделю (дней):", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..7).forEach { d ->
                    FilterChip(
                        selected = targetDays == d,
                        onClick = { targetDays = d },
                        label = { Text("$d дн.") }
                    )
                }
            }
            Text("Напоминание:", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-1 to "Выкл", 480 to "08:00", 960 to "16:00", 1200 to "20:00", 1290 to "21:30").forEach { (mins, lbl) ->
                    FilterChip(
                        selected = reminderMinutes == mins,
                        onClick = { reminderMinutes = mins },
                        label = { Text(lbl) }
                    )
                }
            }
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            title = title,
                            targetDaysPerWeek = targetDays,
                            reminderMinutes = reminderMinutes
                        )
                    )
                },
                enabled = title.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_habit_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Сохранить привычку")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
