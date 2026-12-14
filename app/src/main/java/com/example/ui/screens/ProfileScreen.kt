package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.ai.GeminiModelCatalog
import com.example.data.AiStyle
import com.example.data.ThemeMode
import com.example.data.UiDensity
import com.example.data.UserProfile
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoScreenHeader
import com.example.ui.theme.LocalNeoColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    profile: UserProfile,
    userEmail: String,
    memoryFactsCount: Int,
    onOpenAi: () -> Unit,
    onOpenModelSelector: () -> Unit,
    onOpenMemoryScreen: () -> Unit,
    onUpdateProfile: (UserProfile, String?) -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Unit,
    onClearAiChat: () -> Unit,
    onReopenOnboarding: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val neo = LocalNeoColors.current

    var nameInput by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var gradeInput by remember(profile.gradeOrRole) { mutableStateOf(profile.gradeOrRole) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                onUpdateProfile(profile.copy(avatarUri = uri.toString()), "Аватар обновлён")
            }
        }
    )

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* handled gracefully */ }
    )

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri ->
            if (uri != null) {
                try {
                    val json = onExportJson()
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    }
                    onUpdateProfile(profile, "Резервная копия JSON сохранена")
                } catch (_: Exception) {
                    onUpdateProfile(profile, "Не удалось записать файл экспорта")
                }
            }
        }
    )

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                try {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    if (!text.isNullOrBlank()) {
                        onImportJson(text)
                    }
                } catch (_: Exception) {
                    onUpdateProfile(profile, "Не удалось прочитать файл резервной копии")
                }
            }
        }
    )

    fun requestNotifPermissionIfNeeded(enabled: Boolean) {
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            NeoScreenHeader(
                title = "Профиль",
                subtitle = userEmail.ifBlank { "Персональные настройки" },
                onOpenAi = onOpenAi
            )
        }

        // Personal info & Avatar
        item {
            NeoGlassCard(
                modifier = Modifier.padding(horizontal = 20.dp),
                accentBorder = true
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("profile_avatar_picker"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (profile.avatarUri.isNotBlank()) {
                            AsyncImage(
                                model = profile.avatarUri,
                                contentDescription = "Аватар пользователя",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                Icons.Filled.CameraAlt,
                                contentDescription = "Выбрать аватар",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.displayName.ifBlank { "Пользователь NEO" },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = userEmail.ifBlank { "Аккаунт Google подключён" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(80) },
                    label = { Text("Имя") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = gradeInput,
                    onValueChange = { gradeInput = it.take(80) },
                    label = { Text("Класс, курс или персональная заметка") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        onUpdateProfile(
                            profile.copy(
                                displayName = nameInput.trim(),
                                gradeOrRole = gradeInput.trim()
                            ),
                            "Личные данные сохранены"
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_save_info_btn")
                ) {
                    Text("Сохранить профиль")
                }
            }
        }

        // Theme & UI Density
        item {
            NeoGlassCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text("Оформление и интерфейс", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                Text("Цветовая тема", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = profile.themeMode == mode.name,
                            onClick = { onUpdateProfile(profile.copy(themeMode = mode.name), "Тема: ${mode.labelRu}") },
                            label = { Text(mode.labelRu) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Плотность интерфейса", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UiDensity.entries.forEach { density ->
                        FilterChip(
                            selected = profile.uiDensity == density.name,
                            onClick = { onUpdateProfile(profile.copy(uiDensity = density.name), "Режим: ${density.labelRu}") },
                            label = { Text(density.labelRu) }
                        )
                    }
                }
            }
        }

        // Notifications
        item {
            NeoGlassCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Уведомления и напоминания", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                ProfileToggle("Предстоящие уроки", profile.notifyLessons) {
                    requestNotifPermissionIfNeeded(it)
                    onUpdateProfile(profile.copy(notifyLessons = it), null)
                }
                ProfileToggle("Домашние задания", profile.notifyHomework) {
                    requestNotifPermissionIfNeeded(it)
                    onUpdateProfile(profile.copy(notifyHomework = it), null)
                }
                ProfileToggle("Дедлайны", profile.notifyDeadlines) {
                    requestNotifPermissionIfNeeded(it)
                    onUpdateProfile(profile.copy(notifyDeadlines = it), null)
                }
                ProfileToggle("Запланированные события", profile.notifyEvents) {
                    requestNotifPermissionIfNeeded(it)
                    onUpdateProfile(profile.copy(notifyEvents = it), null)
                }
                ProfileToggle("Привычки", profile.notifyHabits) {
                    requestNotifPermissionIfNeeded(it)
                    onUpdateProfile(profile.copy(notifyHabits = it), null)
                }
                ProfileToggle("Важные задачи", profile.notifyTasks) {
                    requestNotifPermissionIfNeeded(it)
                    onUpdateProfile(profile.copy(notifyTasks = it), null)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Напоминать заранее:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 15, 30, 60).forEach { mins ->
                        FilterChip(
                            selected = profile.reminderLeadMinutes == mins,
                            onClick = { onUpdateProfile(profile.copy(reminderLeadMinutes = mins), "Заблаговременно: $mins мин") },
                            label = { Text("$mins мин") }
                        )
                    }
                }
            }
        }

        // NEO AI 3.0 Settings, Models & NEO Memory
        item(key = "profile_neo_ai") {
            NeoGlassCard(modifier = Modifier.padding(horizontal = 20.dp), aiAccent = true) {
                Text("NEO AI 3.0 и память", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                ProfileToggle("Разрешить доступ к расписанию, ДЗ и задачам", profile.aiDataConsent) {
                    onUpdateProfile(profile.copy(aiDataConsent = it), if (it) "Доступ NEO AI к данным включён" else "Доступ NEO AI отключён")
                }
                ProfileToggle("Учитывать оценки в ответах NEO AI", profile.includeGradesInAi) {
                    onUpdateProfile(profile.copy(includeGradesInAi = it), if (it) "NEO AI учитывает оценки" else "Доступ к оценкам отключён")
                }
                ProfileToggle("Долговременная память NEO Memory", profile.memoryEnabled) {
                    onUpdateProfile(profile.copy(memoryEnabled = it), if (it) "NEO Memory включена" else "NEO Memory отключена")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenModelSelector,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_open_models_btn")
                ) {
                    val label = if (profile.autoModelRouting) "Модели ИИ: Автовыбор Gemini"
                    else "Модель ИИ: ${GeminiModelCatalog.findById(profile.manualModelId).displayName}"
                    Text(label)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenMemoryScreen,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_open_memory_btn")
                ) {
                    Text("Управление NEO Memory (фактов: $memoryFactsCount)")
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Стиль ответов:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiStyle.entries.forEach { st ->
                        FilterChip(
                            selected = profile.aiStyle == st.name,
                            onClick = { onUpdateProfile(profile.copy(aiStyle = st.name), "Стиль AI: ${st.labelRu}") },
                            label = { Text(st.labelRu) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onClearAiChat,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Очистить текущий диалог NEO AI")
                }
            }
        }

        // Data Management & Backup
        item {
            NeoGlassCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text("Управление данными и резервные копии", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { exportLauncher.launch("neo_life_backup.json") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_export_json_btn")
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Экспорт JSON")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_import_json_btn")
                    ) {
                        Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Импорт JSON")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onReopenOnboarding,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Пройти онбординг заново")
                }
            }
        }

        // Version & Sign Out
        item {
            NeoGlassCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Версия приложения", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        text = "NEO LIFE ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = neo.dangerContainer,
                        contentColor = neo.danger
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_sign_out_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Выйти из аккаунта Google")
                }
            }
        }
    }
}

@Composable
private fun ProfileToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
