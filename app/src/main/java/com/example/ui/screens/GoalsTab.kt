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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.GoalItem
import com.example.data.NeoDateUtils
import com.example.data.TaskCategory
import com.example.data.encodeCheckLine
import com.example.data.parseCheckLine
import com.example.ui.components.NeoEmptyState
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoStatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNeoColors

@Composable
fun GoalsTabContent(
    goals: List<GoalItem>,
    onCreateNew: () -> Unit,
    onEditGoal: (GoalItem) -> Unit,
    onToggleMilestone: (GoalItem, Int) -> Unit,
    onDeleteGoal: (String) -> Unit
) {
    val completedGoals = goals.count { it.milestoneLines.isNotEmpty() && it.progressFraction() >= 1f }
    val avgProgress = if (goals.isEmpty()) 0f else goals.map { it.progressFraction() }.average().toFloat()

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
                        Text("Достижение целей", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${(avgProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.headlineLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "Всего: ${goals.size}\nДостигнуто: $completedGoals",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (goals.isEmpty()) {
            item {
                NeoEmptyState(
                    icon = Icons.Filled.Flag,
                    title = "Целей пока нет",
                    description = "Задайте долгосрочную цель, укажите дедлайн и разбейте путь на понятные этапы.",
                    actionLabel = "Создать цель",
                    onAction = onCreateNew,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    actionTestTag = "goals_add_empty"
                )
            }
        } else {
            items(goals, key = { it.id }) { goal ->
                val frac = goal.progressFraction()
                val category = TaskCategory.fromRaw(goal.category)
                NeoGlassCard(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    accentBorder = frac >= 1f,
                    onClick = { onEditGoal(goal) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NeoStatusPill(
                                    text = category.labelRu,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                                if (goal.targetDateEpochMillis > 0L) {
                                    Text(
                                        text = "до ${NeoDateUtils.formatDateRu(goal.targetDateEpochMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(goal.title, style = MaterialTheme.typography.titleLarge)
                            if (goal.description.isNotBlank()) {
                                Text(goal.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { onDeleteGoal(goal.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Удалить цель", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Прогресс этапов", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${(frac * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    if (goal.milestoneLines.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            goal.milestoneLines.forEachIndexed { idx, raw ->
                                val stage = parseCheckLine(raw)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onToggleMilestone(goal, idx) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (stage.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (stage.checked) {
                                            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                    Text(
                                        text = stage.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textDecoration = if (stage.checked) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                }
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
fun GoalEditorSheet(
    initial: GoalItem,
    onDismiss: () -> Unit,
    onSave: (GoalItem) -> Unit
) {
    val neo = LocalNeoColors.current
    var title by remember { mutableStateOf(initial.title) }
    var description by remember { mutableStateOf(initial.description) }
    var category by remember { mutableStateOf(TaskCategory.fromRaw(initial.category)) }
    var horizonDays by remember { mutableIntStateOf(30) }
    val milestones = remember { mutableStateListOf<String>().apply { addAll(initial.milestoneLines) } }
    var newStageText by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial.id.isBlank()) "Новая цель" else "Редактировать цель",
                style = MaterialTheme.typography.headlineMedium
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(160) },
                label = { Text("Название цели *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(1000) },
                label = { Text("Зачем это важно") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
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
            Text("Горизонт достижения", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(14 to "2 недели", 30 to "1 месяц", 90 to "3 месяца", 180 to "Полгода").forEach { (d, lbl) ->
                    FilterChip(
                        selected = horizonDays == d,
                        onClick = { horizonDays = d },
                        label = { Text(lbl) }
                    )
                }
            }
            Text("Этапы и подзадачи", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newStageText,
                    onValueChange = { newStageText = it.take(120) },
                    label = { Text("Добавить этап") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = {
                        if (newStageText.isNotBlank()) {
                            milestones.add(encodeCheckLine(false, newStageText))
                            newStageText = ""
                        }
                    },
                    modifier = Modifier.height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Добавить этап")
                }
            }
            milestones.forEachIndexed { idx, raw ->
                val stage = parseCheckLine(raw)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${idx + 1}. ${stage.text}", modifier = Modifier.weight(1f))
                    IconButton(onClick = { milestones.removeAt(idx) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Удалить этап", tint = neo.danger)
                    }
                }
            }
            Button(
                onClick = {
                    val target = System.currentTimeMillis() + horizonDays * 86_400_000L
                    onSave(
                        initial.copy(
                            title = title,
                            description = description,
                            category = category.name,
                            targetDateEpochMillis = target,
                            milestoneLines = milestones.toList()
                        )
                    )
                },
                enabled = title.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_goal_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Сохранить цель")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
