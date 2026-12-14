package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.GoalItem
import com.example.data.HabitItem
import com.example.data.NoteItem
import com.example.data.TaskItem
import com.example.ui.components.NeoScreenHeader
import com.example.ui.components.NeoSegmentedTabs

@Composable
fun ProductivityHubScreen(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    openCreateSignal: Int,
    tasks: List<TaskItem>,
    habits: List<HabitItem>,
    notes: List<NoteItem>,
    goals: List<GoalItem>,
    onOpenAi: () -> Unit,
    onSaveTask: (TaskItem) -> Unit,
    onCycleTaskStatus: (TaskItem) -> Unit,
    onDeleteTask: (String) -> Unit,
    onSaveHabit: (HabitItem) -> Unit,
    onToggleHabitDate: (HabitItem, String) -> Unit,
    onDeleteHabit: (String) -> Unit,
    onSaveNote: (NoteItem) -> Unit,
    onToggleNotePin: (NoteItem) -> Unit,
    onToggleNoteCheck: (NoteItem, Int) -> Unit,
    onDeleteNote: (String) -> Unit,
    onSaveGoal: (GoalItem) -> Unit,
    onToggleGoalMilestone: (GoalItem, Int) -> Unit,
    onDeleteGoal: (String) -> Unit
) {
    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var showTaskSheet by remember { mutableStateOf(false) }

    var editingHabit by remember { mutableStateOf<HabitItem?>(null) }
    var showHabitSheet by remember { mutableStateOf(false) }

    var editingNote by remember { mutableStateOf<NoteItem?>(null) }
    var showNoteSheet by remember { mutableStateOf(false) }

    var editingGoal by remember { mutableStateOf<GoalItem?>(null) }
    var showGoalSheet by remember { mutableStateOf(false) }

    LaunchedEffect(openCreateSignal) {
        if (openCreateSignal > 0) {
            when (selectedTab) {
                0 -> { editingTask = null; showTaskSheet = true }
                1 -> { editingHabit = null; showHabitSheet = true }
                2 -> { editingNote = null; showNoteSheet = true }
                3 -> { editingGoal = null; showGoalSheet = true }
            }
        }
    }

    val headerSubtitle = when (selectedTab) {
        0 -> "Задачи, приоритеты и дедлайны"
        1 -> "Ежедневные привычки и серии"
        2 -> "Заметки, идеи и чек-листы"
        else -> "Долгосрочные цели и этапы"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            NeoScreenHeader(
                title = "Задачи",
                subtitle = headerSubtitle,
                onOpenAi = onOpenAi
            )
            NeoSegmentedTabs(
                tabs = listOf("Задачи", "Привычки", "Заметки", "Цели"),
                selectedIndex = selectedTab,
                onSelect = onSelectTab,
                modifier = Modifier.padding(horizontal = 20.dp),
                testTagPrefix = "hub_tab"
            )
            Spacer(modifier = Modifier.height(14.dp))

            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    0 -> TasksTabContent(
                        tasks = tasks,
                        onCreateNew = { editingTask = null; showTaskSheet = true },
                        onEditTask = { editingTask = it; showTaskSheet = true },
                        onCycleStatus = onCycleTaskStatus,
                        onDeleteTask = onDeleteTask
                    )
                    1 -> HabitsTabContent(
                        habits = habits,
                        onCreateNew = { editingHabit = null; showHabitSheet = true },
                        onEditHabit = { editingHabit = it; showHabitSheet = true },
                        onToggleHabitDate = onToggleHabitDate,
                        onDeleteHabit = onDeleteHabit
                    )
                    2 -> NotesTabContent(
                        notes = notes,
                        onCreateNew = { editingNote = null; showNoteSheet = true },
                        onEditNote = { editingNote = it; showNoteSheet = true },
                        onTogglePin = onToggleNotePin,
                        onToggleChecklistLine = onToggleNoteCheck,
                        onDeleteNote = onDeleteNote
                    )
                    else -> GoalsTabContent(
                        goals = goals,
                        onCreateNew = { editingGoal = null; showGoalSheet = true },
                        onEditGoal = { editingGoal = it; showGoalSheet = true },
                        onToggleMilestone = onToggleGoalMilestone,
                        onDeleteGoal = onDeleteGoal
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = {
                when (selectedTab) {
                    0 -> { editingTask = null; showTaskSheet = true }
                    1 -> { editingHabit = null; showHabitSheet = true }
                    2 -> { editingNote = null; showNoteSheet = true }
                    else -> { editingGoal = null; showGoalSheet = true }
                }
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 104.dp)
                .testTag("productivity_hub_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Создать")
        }
    }

    if (showTaskSheet) {
        TaskEditorSheet(
            initial = editingTask ?: TaskItem(),
            onDismiss = { showTaskSheet = false },
            onSave = { onSaveTask(it); showTaskSheet = false }
        )
    }

    if (showHabitSheet) {
        HabitEditorSheet(
            initial = editingHabit ?: HabitItem(),
            onDismiss = { showHabitSheet = false },
            onSave = { onSaveHabit(it); showHabitSheet = false }
        )
    }

    if (showNoteSheet) {
        NoteEditorSheet(
            initial = editingNote ?: NoteItem(),
            onDismiss = { showNoteSheet = false },
            onSave = { onSaveNote(it); showNoteSheet = false }
        )
    }

    if (showGoalSheet) {
        GoalEditorSheet(
            initial = editingGoal ?: GoalItem(),
            onDismiss = { showGoalSheet = false },
            onSave = { onSaveGoal(it); showGoalSheet = false }
        )
    }
}
