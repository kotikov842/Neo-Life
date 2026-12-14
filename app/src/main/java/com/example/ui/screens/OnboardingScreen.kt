package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.HabitItem
import com.example.data.Lesson
import com.example.data.NeoDateUtils
import com.example.data.TaskCategory
import com.example.data.UserProfile
import com.example.ui.components.NeoBackgroundBox
import com.example.ui.components.NeoGlassCard
import com.example.ui.theme.LocalNeoColors

private val HABIT_PRESETS = listOf(
    "Читать 20 минут",
    "Учить английский",
    "Делать зарядку",
    "Выполнять домашние задания",
    "Ложиться спать вовремя"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialProfile: UserProfile,
    onFinish: (UserProfile, List<Lesson>, List<HabitItem>) -> Unit
) {
    val neo = LocalNeoColors.current
    var step by remember { mutableIntStateOf(0) } // 0..6 (7 steps)

    var displayName by remember { mutableStateOf(initialProfile.displayName) }
    var gradeOrRole by remember { mutableStateOf(initialProfile.gradeOrRole) }
    var avatarUri by remember { mutableStateOf(initialProfile.avatarUri) }

    val draftLessons = remember { mutableStateListOf<Lesson>() }
    var lessonSubject by remember { mutableStateOf("") }
    var lessonDay by remember { mutableIntStateOf(1) }
    var lessonRoom by remember { mutableStateOf("") }

    val selectedCategories = remember {
        mutableStateListOf<String>().apply {
            addAll(initialProfile.preferredCategories.ifEmpty { listOf("STUDY", "PERSONAL", "HEALTH") })
        }
    }

    val selectedHabits = remember { mutableStateListOf<String>() }
    var customHabit by remember { mutableStateOf("") }

    var notifyLessons by remember { mutableStateOf(true) }
    var notifyHomework by remember { mutableStateOf(true) }
    var notifyDeadlines by remember { mutableStateOf(true) }
    var notifyHabits by remember { mutableStateOf(true) }
    var notifyTasks by remember { mutableStateOf(true) }
    var notifyEvents by remember { mutableStateOf(true) }
    var aiConsent by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) avatarUri = uri.toString() }
    )

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* Handled gracefully */ }
    )

    fun finishAll() {
        val finalProfile = initialProfile.copy(
            displayName = displayName.trim().ifBlank { "Пользователь" },
            gradeOrRole = gradeOrRole.trim(),
            avatarUri = avatarUri,
            onboardingCompleted = true,
            preferredCategories = selectedCategories.toList().ifEmpty { listOf(TaskCategory.STUDY.name) },
            aiDataConsent = aiConsent,
            notifyLessons = notifyLessons,
            notifyHomework = notifyHomework,
            notifyDeadlines = notifyDeadlines,
            notifyEvents = notifyEvents,
            notifyHabits = notifyHabits,
            notifyTasks = notifyTasks
        )
        val habits = selectedHabits.map { HabitItem(title = it, targetDaysPerWeek = 7) }
        onFinish(finalProfile, draftLessons.toList(), habits)
    }

    NeoBackgroundBox(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Top Progress Bar & Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step > 0) {
                    IconButton(
                        onClick = { step -= 1 },
                        modifier = Modifier.testTag("onboarding_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }

                Text(
                    text = "Шаг ${step + 1} из 7",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (step in 2..5) {
                    TextButton(
                        onClick = { step += 1 },
                        modifier = Modifier.testTag("onboarding_skip_btn")
                    ) {
                        Text("Пропустить", color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    Spacer(modifier = Modifier.width(64.dp))
                }
            }

            LinearProgressIndicator(
                progress = { (step + 1) / 7f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(20.dp))

            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f),
                label = "onboardingStep"
            ) { currentStep ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (currentStep) {
                        0 -> {
                            // Step 1: Welcome
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    border = BorderStroke(1.5.dp, neo.glassBorderAccent),
                                    modifier = Modifier.size(140.dp)
                                ) {
                                    Image(
                                        painter = painterResource(R.drawable.img_neo_ai_orb_1797241584846),
                                        contentDescription = "NEO LIFE",
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }
                            Text(
                                text = "Добро пожаловать в NEO LIFE",
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Ваша личная операционная система для учёбы, расписания, задач, привычек, заметок, целей и персонального ассистента NEO AI.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            NeoGlassCard(accentBorder = true) {
                                Text(
                                    text = "Чистый старт без лишнего шума",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Вы можете настроить профиль, расписание и привычки прямо сейчас или пропустить необязательные шаги и заполнить разделы позже.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        1 -> {
                            // Step 2: Profile
                            Text(
                                text = "Создание профиля",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Как NEO LIFE должен обращаться к вам на главном экране?",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .clickable {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (avatarUri.isNotBlank()) {
                                        AsyncImage(
                                            model = avatarUri,
                                            contentDescription = "Аватар",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.CameraAlt,
                                            contentDescription = "Выбрать фото",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Выбрать аватар")
                                }
                            }
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it.take(80) },
                                label = { Text("Ваше имя") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_name_input"),
                                shape = RoundedCornerShape(16.dp)
                            )
                            OutlinedTextField(
                                value = gradeOrRole,
                                onValueChange = { gradeOrRole = it.take(80) },
                                label = { Text("Класс, курс или роль (необязательно)") },
                                placeholder = { Text("Например: 10А класс") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp)
                            )
                        }

                        2 -> {
                            // Step 3: Schedule setup
                            Text(
                                text = "Настройка расписания",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Добавьте несколько предметов или пропустите — полное расписание всегда доступно в разделе «Школа».",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            NeoGlassCard {
                                OutlinedTextField(
                                    value = lessonSubject,
                                    onValueChange = { lessonSubject = it.take(80) },
                                    label = { Text("Название предмета") },
                                    placeholder = { Text("Например: Математика") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    (1..6).forEach { d ->
                                        FilterChip(
                                            selected = lessonDay == d,
                                            onClick = { lessonDay = d },
                                            label = { Text(NeoDateUtils.dayOfWeekShortRu(d)) }
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = lessonRoom,
                                    onValueChange = { lessonRoom = it.take(30) },
                                    label = { Text("Кабинет (необязательно)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        if (lessonSubject.isNotBlank()) {
                                            val start = 510 + draftLessons.count { it.dayOfWeek == lessonDay } * 55
                                            draftLessons.add(
                                                Lesson(
                                                    subject = lessonSubject.trim(),
                                                    dayOfWeek = lessonDay,
                                                    startMinutes = start,
                                                    endMinutes = start + 45,
                                                    room = lessonRoom.trim()
                                                )
                                            )
                                            lessonSubject = ""
                                            lessonRoom = ""
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Добавить урок")
                                }
                            }
                            draftLessons.forEachIndexed { idx, l ->
                                NeoGlassCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(l.subject, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "${NeoDateUtils.dayOfWeekFullRu(l.dayOfWeek)} • ${NeoDateUtils.formatMinutes(l.startMinutes)}–${NeoDateUtils.formatMinutes(l.endMinutes)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { draftLessons.removeAt(idx) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Удалить", tint = neo.danger)
                                        }
                                    }
                                }
                            }
                        }

                        3 -> {
                            // Step 4: Task Categories
                            Text(
                                text = "Категории задач",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Выберите основные направления, которые хотите отслеживать в первую очередь.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                TaskCategory.entries.forEach { cat ->
                                    val isSelected = selectedCategories.contains(cat.name)
                                    NeoGlassCard(
                                        accentBorder = isSelected,
                                        onClick = {
                                            if (isSelected && selectedCategories.size > 1) {
                                                selectedCategories.remove(cat.name)
                                            } else if (!isSelected) {
                                                selectedCategories.add(cat.name)
                                            }
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = cat.labelRu,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = "Выбрано",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        4 -> {
                            // Step 5: Habits setup (optional presets)
                            Text(
                                text = "Привычки дня",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Отметьте привычки, которые хотите добавить сразу, или оставьте список пустым для чистого старта.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HABIT_PRESETS.forEach { preset ->
                                    val chosen = selectedHabits.contains(preset)
                                    FilterChip(
                                        selected = chosen,
                                        onClick = {
                                            if (chosen) selectedHabits.remove(preset) else selectedHabits.add(preset)
                                        },
                                        label = { Text(preset) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customHabit,
                                    onValueChange = { customHabit = it.take(100) },
                                    label = { Text("Своя привычка") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                Button(
                                    onClick = {
                                        val trimmed = customHabit.trim()
                                        if (trimmed.isNotEmpty() && !selectedHabits.contains(trimmed)) {
                                            selectedHabits.add(trimmed)
                                            customHabit = ""
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(54.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Добавить")
                                }
                            }
                        }

                        5 -> {
                            // Step 6: Notifications
                            Text(
                                text = "Умные уведомления",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Настройте, о чём NEO LIFE будет напоминать. Разрешение запрашивается только при включении.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            NeoGlassCard {
                                NotificationSwitchRow("Предстоящие уроки", notifyLessons) { notifyLessons = it }
                                NotificationSwitchRow("Домашние задания", notifyHomework) { notifyHomework = it }
                                NotificationSwitchRow("Дедлайны и сроки", notifyDeadlines) { notifyDeadlines = it }
                                NotificationSwitchRow("Привычки", notifyHabits) { notifyHabits = it }
                                NotificationSwitchRow("Важные задачи", notifyTasks) { notifyTasks = it }
                                NotificationSwitchRow("События календаря", notifyEvents) { notifyEvents = it }
                            }
                            OutlinedButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Разрешить системные уведомления")
                            }
                        }

                        else -> {
                            // Step 7: Ready + AI consent option
                            Text(
                                text = "NEO LIFE готов к работе",
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Все разделы синхронизируются с вашим аккаунтом. При желании вы можете сразу разрешить NEO AI анализировать ваше расписание и задачи.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            NeoGlassCard(aiAccent = true) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Доступ NEO AI к данным",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Позволяет ассистенту строить план дня по вашим реальным урокам, ДЗ и задачам (можно изменить в любой момент).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Switch(
                                        checked = aiConsent,
                                        onCheckedChange = { aiConsent = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    if (step < 6) step += 1 else finishAll()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_next_btn"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = when (step) {
                        0 -> "Начать настройку"
                        6 -> "Перейти на Главную"
                        else -> "Продолжить"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun NotificationSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
