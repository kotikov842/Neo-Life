package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.ExamItem
import com.example.data.ExamType
import com.example.data.GradeItem
import com.example.data.HomeworkItem
import com.example.data.Lesson
import com.example.data.NeoDateUtils
import com.example.school.SchoolPortalConnector
import com.example.ui.components.NeoEmptyState
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoScreenHeader
import com.example.ui.components.NeoStatusPill
import com.example.ui.components.SmartSchoolLiveBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNeoColors
import com.example.viewmodel.DiaryImportState
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchoolScreen(
    lessons: List<Lesson>,
    homework: List<HomeworkItem>,
    exams: List<ExamItem>,
    grades: List<GradeItem>,
    portalConnector: SchoolPortalConnector,
    diaryImportState: DiaryImportState,
    initialSubTab: Int,
    openAddHomeworkSignal: Int,
    onOpenAi: () -> Unit,
    onOpenHomeworkAgent: (HomeworkItem) -> Unit,
    onOpenExamPrepAi: (ExamItem) -> Unit,
    onParseDiaryScreenshots: (List<Uri>) -> Unit,
    onParseDiaryFile: (String, String) -> Unit,
    onCommitDiaryImport: (List<Lesson>, List<HomeworkItem>) -> Unit,
    onDismissDiaryImport: () -> Unit,
    onSaveLesson: (Lesson) -> Unit,
    onDeleteLesson: (String) -> Unit,
    onSaveHomework: (HomeworkItem) -> Unit,
    onToggleHomework: (HomeworkItem) -> Unit,
    onDeleteHomework: (String) -> Unit,
    onSaveExam: (ExamItem) -> Unit,
    onToggleExamPrep: (ExamItem) -> Unit,
    onDeleteExam: (String) -> Unit,
    onSaveGrade: (GradeItem) -> Unit,
    onDeleteGrade: (String) -> Unit
) {
    val neo = LocalNeoColors.current
    var selectedTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab.coerceIn(0, 4)) }
    var selectedDay by remember { mutableIntStateOf(NeoDateUtils.currentDayOfWeekMon1()) }

    var editingLesson by remember { mutableStateOf<Lesson?>(null) }
    var showLessonSheet by remember { mutableStateOf(false) }

    var editingHw by remember { mutableStateOf<HomeworkItem?>(null) }
    var showHwSheet by remember { mutableStateOf(false) }

    var editingExam by remember { mutableStateOf<ExamItem?>(null) }
    var showExamSheet by remember { mutableStateOf(false) }

    var showGradeSheet by remember { mutableStateOf(false) }

    LaunchedEffect(openAddHomeworkSignal) {
        if (openAddHomeworkSignal > 0) {
            selectedTab = 1
            editingHw = null
            showHwSheet = true
        }
    }

    val dayLessons = remember(lessons, selectedDay) {
        lessons.filter { it.dayOfWeek == selectedDay }.sortedBy { it.startMinutes }
    }
    val sortedHw = remember(homework) {
        homework.sortedWith(
            compareBy<HomeworkItem> { it.completed }
                .thenBy { if (it.dueEpochMillis > 0L) it.dueEpochMillis else Long.MAX_VALUE }
        )
    }
    val sortedExams = remember(exams) {
        exams.sortedWith(
            compareBy<ExamItem> { it.prepCompleted }
                .thenBy { if (it.dateEpochMillis > 0L) it.dateEpochMillis else Long.MAX_VALUE }
        )
    }
    val overallGpa = remember(grades) {
        if (grades.isEmpty()) 0.0 else {
            val totalWeight = grades.sumOf { it.weight }.coerceAtLeast(0.1)
            grades.sumOf { it.score * it.weight } / totalWeight
        }
    }
    val gradesBySubject = remember(grades) { grades.groupBy { it.subject }.entries.toList() }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 136.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "school_header", contentType = "header") {
                NeoScreenHeader(
                    title = "Smart School",
                    subtitle = "Живые таймеры, ДЗ-агент, контрольные и дневник",
                    onOpenAi = onOpenAi
                )
            }

            // Isolated leaf live timer banner (ticks every second without recomposing list)
            item(key = "school_live_banner", contentType = "live_banner") {
                SmartSchoolLiveBanner(
                    lessons = lessons,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }

            // Sub-tabs
            item(key = "school_tabs", contentType = "tabs") {
                val tabs = remember { listOf("Уроки", "ДЗ", "Контрольные", "Оценки", "Моя школа") }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tabs.indices.toList(), key = { "tab_$it" }) { idx ->
                        FilterChip(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            label = { Text(tabs[idx]) },
                            modifier = Modifier.testTag("school_tab_$idx")
                        )
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    item(key = "day_selector", contentType = "day_strip") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items((1..7).toList(), key = { "day_$it" }) { d ->
                                FilterChip(
                                    selected = selectedDay == d,
                                    onClick = { selectedDay = d },
                                    label = { Text(NeoDateUtils.dayOfWeekShortRu(d)) }
                                )
                            }
                        }
                    }

                    if (dayLessons.isEmpty()) {
                        item(key = "empty_lessons", contentType = "empty") {
                            NeoEmptyState(
                                icon = Icons.Filled.Schedule,
                                title = "На ${NeoDateUtils.dayOfWeekFullRu(selectedDay).lowercase()} уроков нет",
                                description = "Добавьте уроки вручную или перенесите расписание по скриншоту на вкладке «Моя школа».",
                                actionLabel = "Добавить урок",
                                onAction = {
                                    editingLesson = Lesson(dayOfWeek = selectedDay)
                                    showLessonSheet = true
                                },
                                modifier = Modifier.padding(horizontal = 20.dp),
                                actionTestTag = "school_add_lesson_empty"
                            )
                        }
                    } else {
                        items(
                            items = dayLessons,
                            key = { it.id },
                            contentType = { "lesson_card" }
                        ) { lesson ->
                            NeoGlassCard(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                onClick = {
                                    editingLesson = lesson
                                    showLessonSheet = true
                                }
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
                                            Text(
                                                text = "${NeoDateUtils.formatMinutes(lesson.startMinutes)}–${NeoDateUtils.formatMinutes(lesson.endMinutes)}",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (lesson.status == "CANCELLED") {
                                                NeoStatusPill("Отменён", neo.dangerContainer, neo.danger)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = lesson.subject,
                                            style = MaterialTheme.typography.titleMedium,
                                            textDecoration = if (lesson.status == "CANCELLED") TextDecoration.LineThrough else TextDecoration.None
                                        )
                                        val details = listOfNotNull(
                                            lesson.room.takeIf { it.isNotBlank() }?.let { "Каб. $it" },
                                            lesson.teacher.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ")
                                        if (details.isNotBlank()) {
                                            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    IconButton(onClick = { onDeleteLesson(lesson.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Удалить урок", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (sortedHw.isEmpty()) {
                        item(key = "empty_hw", contentType = "empty") {
                            NeoEmptyState(
                                icon = Icons.Filled.MenuBook,
                                title = "Домашних заданий нет",
                                description = "Добавляйте ДЗ и разбирайте сложные задания с NEO Homework Agent (включая фото из учебника).",
                                actionLabel = "Добавить ДЗ",
                                onAction = {
                                    editingHw = null
                                    showHwSheet = true
                                },
                                modifier = Modifier.padding(horizontal = 20.dp),
                                actionTestTag = "school_add_hw_empty"
                            )
                        }
                    } else {
                        items(
                            items = sortedHw,
                            key = { it.id },
                            contentType = { "hw_card" }
                        ) { hw ->
                            val hoursLeft = if (hw.dueEpochMillis > 0L) {
                                ((hw.dueEpochMillis - System.currentTimeMillis()) / 3_600_000L)
                            } else null
                            NeoGlassCard(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                onClick = {
                                    editingHw = hw
                                    showHwSheet = true
                                }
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
                                                if (hw.completed) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                            .clickable { onToggleHomework(hw) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (hw.completed) {
                                            Icon(Icons.Filled.Check, contentDescription = "Выполнено", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(hw.subject, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                            if (!hw.completed && hoursLeft != null) {
                                                val badgeText = when {
                                                    hoursLeft < 0 -> "Просрочено"
                                                    hoursLeft < 24 -> "${hoursLeft}ч"
                                                    else -> "${hoursLeft / 24}д"
                                                }
                                                NeoStatusPill(
                                                    text = badgeText,
                                                    containerColor = if (hoursLeft < 0) neo.dangerContainer else neo.warningContainer,
                                                    contentColor = if (hoursLeft < 0) neo.danger else neo.warning
                                                )
                                            }
                                        }
                                        Text(
                                            text = hw.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            textDecoration = if (hw.completed) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                        if (hw.description.isNotBlank()) {
                                            Text(hw.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(
                                            text = "Срок: ${NeoDateUtils.formatDateRu(hw.dueEpochMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteHomework(hw.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Удалить ДЗ", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { onOpenHomeworkAgent(hw) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("hw_agent_launch_${hw.id}")
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = neo.aiAccent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Разобрать с NEO Homework Agent", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Exams / Tests / Quizzes tab
                    if (sortedExams.isEmpty()) {
                        item(key = "empty_exams", contentType = "empty") {
                            NeoEmptyState(
                                icon = Icons.Filled.EventNote,
                                title = "Контрольных и экзаменов нет",
                                description = "Записывайте контрольные, самостоятельные и проекты — NEO AI поможет подготовиться заранее.",
                                actionLabel = "Добавить контрольную",
                                onAction = {
                                    editingExam = null
                                    showExamSheet = true
                                },
                                modifier = Modifier.padding(horizontal = 20.dp),
                                actionTestTag = "school_add_exam_empty"
                            )
                        }
                    } else {
                        items(
                            items = sortedExams,
                            key = { it.id },
                            contentType = { "exam_card" }
                        ) { exam ->
                            val daysLeft = ((exam.dateEpochMillis - System.currentTimeMillis()) / 86_400_000L).toInt()
                            NeoGlassCard(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                accentBorder = !exam.prepCompleted && daysLeft in 0..3,
                                onClick = {
                                    editingExam = exam
                                    showExamSheet = true
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (exam.prepCompleted) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                            .clickable { onToggleExamPrep(exam) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (exam.prepCompleted) {
                                            Icon(Icons.Filled.Check, contentDescription = "Подготовка завершена", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            NeoStatusPill(
                                                text = ExamType.fromRaw(exam.examType).labelRu,
                                                containerColor = neo.warningContainer,
                                                contentColor = neo.warning
                                            )
                                            Text(exam.subject, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = exam.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            textDecoration = if (exam.prepCompleted) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                        Text(
                                            text = buildString {
                                                append(NeoDateUtils.formatDateRu(exam.dateEpochMillis))
                                                if (!exam.prepCompleted) {
                                                    append(
                                                        when {
                                                            daysLeft < 0 -> " • Прошла"
                                                            daysLeft == 0 -> " • Сегодня"
                                                            daysLeft == 1 -> " • Завтра"
                                                            else -> " • Через $daysLeft дн."
                                                        }
                                                    )
                                                }
                                                if (exam.room.isNotBlank()) append(" • Каб. ${exam.room}")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (exam.notes.isNotBlank()) {
                                            Text(exam.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    IconButton(onClick = { onDeleteExam(exam.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Удалить контрольную", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { onOpenExamPrepAi(exam) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = neo.aiAccent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Подготовиться с NEO AI", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item(key = "gpa_summary", contentType = "gpa") {
                        NeoGlassCard(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            accentBorder = true
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Средний балл", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = if (grades.isEmpty()) "—" else String.format(Locale.US, "%.2f", overallGpa),
                                        style = MaterialTheme.typography.displayMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "Оценок: ${grades.size}\nПредметов: ${gradesBySubject.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (grades.isEmpty()) {
                        item(key = "empty_grades", contentType = "empty") {
                            NeoEmptyState(
                                icon = Icons.Filled.Grade,
                                title = "История оценок пуста",
                                description = "Добавляйте оценки с весом работ — NEO LIFE автоматически рассчитает средний балл по предметам.",
                                actionLabel = "Добавить оценку",
                                onAction = { showGradeSheet = true },
                                modifier = Modifier.padding(horizontal = 20.dp),
                                actionTestTag = "school_add_grade_empty"
                            )
                        }
                    } else {
                        items(
                            items = gradesBySubject,
                            key = { it.key },
                            contentType = { "grade_subject" }
                        ) { (subject, list) ->
                            val avg = list.sumOf { it.score * it.weight } / list.sumOf { it.weight }.coerceAtLeast(0.1)
                            val maxVal = list.maxOfOrNull { it.maxScore }?.coerceAtLeast(1.0) ?: 5.0
                            NeoGlassCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(subject, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = String.format(Locale.US, "%.2f", avg),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { (avg / maxVal).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    list.sortedByDescending { it.dateEpochMillis }.forEach { g ->
                                        NeoStatusPill(
                                            text = "${if (g.score % 1.0 == 0.0) g.score.toInt() else g.score}${if (g.note.isNotBlank()) " · ${g.note.take(16)}" else ""}",
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.clickable { onDeleteGrade(g.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    item(key = "diary_import_section", contentType = "diary_import") {
                        SchoolDiaryImportSection(
                            portalConnector = portalConnector,
                            diaryImportState = diaryImportState,
                            onParseScreenshots = onParseDiaryScreenshots,
                            onParseFile = onParseDiaryFile,
                            onCommitImport = onCommitDiaryImport,
                            onDismissImport = onDismissDiaryImport
                        )
                    }
                }
            }
        }

        if (selectedTab in 0..3) {
            FloatingActionButton(
                onClick = {
                    when (selectedTab) {
                        0 -> { editingLesson = null; showLessonSheet = true }
                        1 -> { editingHw = null; showHwSheet = true }
                        2 -> { editingExam = null; showExamSheet = true }
                        3 -> showGradeSheet = true
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 104.dp)
                    .testTag("school_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить запись")
            }
        }
    }

    if (showLessonSheet) {
        LessonEditorSheet(
            initial = editingLesson ?: Lesson(dayOfWeek = selectedDay),
            onDismiss = { showLessonSheet = false },
            onSave = {
                onSaveLesson(it)
                showLessonSheet = false
            }
        )
    }

    if (showHwSheet) {
        HomeworkEditorSheet(
            initial = editingHw ?: HomeworkItem(dueEpochMillis = System.currentTimeMillis() + 86_400_000L),
            onDismiss = { showHwSheet = false },
            onSave = {
                onSaveHomework(it)
                showHwSheet = false
            }
        )
    }

    if (showExamSheet) {
        ExamEditorSheet(
            initial = editingExam ?: ExamItem(dateEpochMillis = System.currentTimeMillis() + 3 * 86_400_000L),
            onDismiss = { showExamSheet = false },
            onSave = {
                onSaveExam(it)
                showExamSheet = false
            }
        )
    }

    if (showGradeSheet) {
        GradeEditorSheet(
            onDismiss = { showGradeSheet = false },
            onSave = {
                onSaveGrade(it)
                showGradeSheet = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ExamEditorSheet(
    initial: ExamItem,
    onDismiss: () -> Unit,
    onSave: (ExamItem) -> Unit
) {
    var subject by remember { mutableStateOf(initial.subject) }
    var title by remember { mutableStateOf(initial.title) }
    var examType by remember { mutableStateOf(ExamType.fromRaw(initial.examType)) }
    var daysAhead by remember { mutableIntStateOf(3) }
    var room by remember { mutableStateOf(initial.room) }
    var notes by remember { mutableStateOf(initial.notes) }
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
                text = if (initial.id.isBlank()) "Новая контрольная / экзамен" else "Редактировать контрольную",
                style = MaterialTheme.typography.headlineSmall
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExamType.entries.forEach { t ->
                    FilterChip(
                        selected = examType == t,
                        onClick = { examType = t },
                        label = { Text(t.labelRu) }
                    )
                }
            }
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it.take(100) },
                label = { Text("Предмет *") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(160) },
                label = { Text("Тема работы *") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Text("Когда пройдёт:", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Сегодня", 1 to "Завтра", 3 to "Через 3 дня", 7 to "Через неделю", 14 to "Через 2 нед.").forEach { (d, lbl) ->
                    FilterChip(
                        selected = daysAhead == d,
                        onClick = { daysAhead = d },
                        label = { Text(lbl) }
                    )
                }
            }
            OutlinedTextField(
                value = room,
                onValueChange = { room = it.take(40) },
                label = { Text("Кабинет (необязательно)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(1000) },
                label = { Text("Что повторить / темы") },
                minLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Напомнить заранее", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = reminder, onCheckedChange = { reminder = it })
            }
            Button(
                onClick = {
                    val dateMs = System.currentTimeMillis() + daysAhead * 86_400_000L
                    onSave(
                        initial.copy(
                            subject = subject,
                            title = title,
                            examType = examType.name,
                            dateEpochMillis = dateMs,
                            room = room,
                            notes = notes,
                            reminderEnabled = reminder
                        )
                    )
                },
                enabled = subject.isNotBlank() && title.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_exam_btn")
            ) {
                Text("Сохранить контрольную")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LessonEditorSheet(
    initial: Lesson,
    onDismiss: () -> Unit,
    onSave: (Lesson) -> Unit
) {
    var subject by remember { mutableStateOf(initial.subject) }
    var day by remember { mutableIntStateOf(initial.dayOfWeek) }
    var startHour by remember { mutableStateOf((initial.startMinutes / 60).toString()) }
    var startMin by remember { mutableStateOf((initial.startMinutes % 60).toString().padStart(2, '0')) }
    var endHour by remember { mutableStateOf((initial.endMinutes / 60).toString()) }
    var endMin by remember { mutableStateOf((initial.endMinutes % 60).toString().padStart(2, '0')) }
    var room by remember { mutableStateOf(initial.room) }
    var teacher by remember { mutableStateOf(initial.teacher) }
    var cancelled by remember { mutableStateOf(initial.status == "CANCELLED") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial.id.isBlank()) "Новый урок" else "Редактировать урок",
                style = MaterialTheme.typography.headlineMedium
            )
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it.take(100) },
                label = { Text("Предмет *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..7).forEach { d ->
                    FilterChip(
                        selected = day == d,
                        onClick = { day = d },
                        label = { Text(NeoDateUtils.dayOfWeekShortRu(d)) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startHour,
                    onValueChange = { startHour = it.filter(Char::isDigit).take(2) },
                    label = { Text("Нач. ч") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = startMin,
                    onValueChange = { startMin = it.filter(Char::isDigit).take(2) },
                    label = { Text("Нач. м") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = endHour,
                    onValueChange = { endHour = it.filter(Char::isDigit).take(2) },
                    label = { Text("Кон. ч") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = endMin,
                    onValueChange = { endMin = it.filter(Char::isDigit).take(2) },
                    label = { Text("Кон. м") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it.take(40) },
                    label = { Text("Кабинет") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it.take(100) },
                    label = { Text("Учитель") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(14.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Урок отменён", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = cancelled, onCheckedChange = { cancelled = it })
            }
            Button(
                onClick = {
                    val sH = (startHour.toIntOrNull() ?: 8).coerceIn(0, 23)
                    val sM = (startMin.toIntOrNull() ?: 30).coerceIn(0, 59)
                    val eH = (endHour.toIntOrNull() ?: 9).coerceIn(0, 23)
                    val eM = (endMin.toIntOrNull() ?: 15).coerceIn(0, 59)
                    val sTotal = sH * 60 + sM
                    val eTotal = maxOf(sTotal + 15, eH * 60 + eM).coerceAtMost(1440)
                    onSave(
                        initial.copy(
                            subject = subject,
                            dayOfWeek = day,
                            startMinutes = sTotal,
                            endMinutes = eTotal,
                            room = room,
                            teacher = teacher,
                            status = if (cancelled) "CANCELLED" else "ACTIVE"
                        )
                    )
                },
                enabled = subject.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_lesson_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Сохранить урок")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HomeworkEditorSheet(
    initial: HomeworkItem,
    onDismiss: () -> Unit,
    onSave: (HomeworkItem) -> Unit
) {
    var subject by remember { mutableStateOf(initial.subject) }
    var title by remember { mutableStateOf(initial.title) }
    var description by remember { mutableStateOf(initial.description) }
    var daysAhead by remember { mutableIntStateOf(1) }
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
                text = if (initial.id.isBlank()) "Новое домашнее задание" else "Редактировать ДЗ",
                style = MaterialTheme.typography.headlineMedium
            )
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it.take(100) },
                label = { Text("Предмет *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(160) },
                label = { Text("Задание *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(1000) },
                label = { Text("Подробности (необязательно)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Text("Срок сдачи:", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Сегодня", 1 to "Завтра", 2 to "Через 2 дня", 7 to "Через неделю").forEach { (d, lbl) ->
                    FilterChip(
                        selected = daysAhead == d,
                        onClick = { daysAhead = d },
                        label = { Text(lbl) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Напомнить о сроке", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = reminder, onCheckedChange = { reminder = it })
            }
            Button(
                onClick = {
                    val due = System.currentTimeMillis() + daysAhead * 86_400_000L
                    onSave(
                        initial.copy(
                            subject = subject,
                            title = title,
                            description = description,
                            dueEpochMillis = due,
                            reminderEnabled = reminder
                        )
                    )
                },
                enabled = subject.isNotBlank() && title.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_hw_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Сохранить задание")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GradeEditorSheet(
    onDismiss: () -> Unit,
    onSave: (GradeItem) -> Unit
) {
    var subject by remember { mutableStateOf("") }
    var scoreText by remember { mutableStateOf("5") }
    var weightText by remember { mutableStateOf("1.0") }
    var note by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Новая оценка", style = MaterialTheme.typography.headlineMedium)
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it.take(100) },
                label = { Text("Предмет *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("5", "4", "3", "2").forEach { preset ->
                    FilterChip(
                        selected = scoreText == preset,
                        onClick = { scoreText = preset },
                        label = { Text(preset) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = scoreText,
                    onValueChange = { scoreText = it.take(5) },
                    label = { Text("Оценка / балл") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.take(4) },
                    label = { Text("Вес (1.0–3.0)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(300) },
                label = { Text("Комментарий (например: Контрольная)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Button(
                onClick = {
                    val s = (scoreText.replace(',', '.').toDoubleOrNull() ?: 5.0).coerceIn(1.0, 100.0)
                    val w = (weightText.replace(',', '.').toDoubleOrNull() ?: 1.0).coerceIn(0.1, 10.0)
                    onSave(
                        GradeItem(
                            subject = subject,
                            score = s,
                            maxScore = if (s > 5.0) 100.0 else 5.0,
                            weight = w,
                            note = note,
                            dateEpochMillis = System.currentTimeMillis()
                        )
                    )
                },
                enabled = subject.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_grade_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Сохранить оценку")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
