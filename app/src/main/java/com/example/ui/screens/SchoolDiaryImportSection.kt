package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.HomeworkItem
import com.example.data.Lesson
import com.example.data.NeoDateUtils
import com.example.school.SchoolPortalConnector
import com.example.school.SchoolPortalType
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoStatusPill
import com.example.ui.theme.LocalNeoColors
import com.example.viewmodel.DiaryImportState

@Composable
fun SchoolDiaryImportSection(
    portalConnector: SchoolPortalConnector,
    diaryImportState: DiaryImportState,
    onParseScreenshots: (List<Uri>) -> Unit,
    onParseFile: (fileName: String, content: String) -> Unit,
    onCommitImport: (List<Lesson>, List<HomeworkItem>) -> Unit,
    onDismissImport: () -> Unit
) {
    val context = LocalContext.current
    val neo = LocalNeoColors.current

    val screenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3),
        onResult = { uris ->
            if (uris.isNotEmpty()) onParseScreenshots(uris)
        }
    )

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                runCatching {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    } ?: "schedule.csv"
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    if (text.isNotBlank()) {
                        onParseFile(name, text)
                    }
                }
            }
        }
    )

    Column(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Real working import card (Screenshots + JSON/CSV/ICS)
        NeoGlassCard(aiAccent = true) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = neo.aiAccent)
                Text("Импорт из «Моя школа. Дневник»", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Перенесите расписание и ДЗ за 10 секунд без ввода пароля Госуслуг: выберите скриншоты дневника (NEO AI распознает уроки, время, кабинеты и ДЗ) или загрузите файл JSON / CSV / ICS.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    screenshotPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                enabled = diaryImportState !is DiaryImportState.Parsing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diary_import_screenshot_btn")
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Распознать скриншот дневника (NEO AI)")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    filePicker.launch(
                        arrayOf(
                            "application/json",
                            "text/csv",
                            "text/comma-separated-values",
                            "text/calendar",
                            "text/plain"
                        )
                    )
                },
                enabled = diaryImportState !is DiaryImportState.Parsing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diary_import_file_btn")
            ) {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Импорт файла JSON / CSV / ICS")
            }
        }

        // Import state feedback & confirmation preview
        when (diaryImportState) {
            DiaryImportState.Idle -> Unit
            is DiaryImportState.Parsing -> {
                NeoGlassCard(aiAccent = true) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = neo.aiAccent)
                        Text(diaryImportState.message, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            is DiaryImportState.Error -> {
                NeoGlassCard {
                    Text("Не удалось импортировать", style = MaterialTheme.typography.titleSmall, color = neo.danger)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(diaryImportState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = onDismissImport, shape = RoundedCornerShape(12.dp)) {
                        Text("Закрыть")
                    }
                }
            }

            is DiaryImportState.Preview -> {
                val parsed = diaryImportState.parsed
                val selectedLessonIdx = remember(parsed) {
                    mutableStateMapOf<Int, Boolean>().apply {
                        parsed.lessons.indices.forEach { put(it, true) }
                    }
                }
                val selectedHwIdx = remember(parsed) {
                    mutableStateMapOf<Int, Boolean>().apply {
                        parsed.homework.indices.forEach { put(it, true) }
                    }
                }

                NeoGlassCard(accentBorder = true) {
                    Text("Предпросмотр импорта", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = parsed.noteSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (parsed.lessons.isNotEmpty()) {
                        Text("Уроки (${parsed.lessons.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        parsed.lessons.forEachIndexed { idx, lesson ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = selectedLessonIdx[idx] == true,
                                    onCheckedChange = { selectedLessonIdx[idx] = it }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lesson.subject, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "${NeoDateUtils.dayOfWeekShortRu(lesson.dayOfWeek)} • ${NeoDateUtils.formatMinutes(lesson.startMinutes)}–${NeoDateUtils.formatMinutes(lesson.endMinutes)}" +
                                            if (lesson.room.isNotBlank()) " • Каб. ${lesson.room}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (parsed.homework.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Домашние задания (${parsed.homework.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        parsed.homework.forEachIndexed { idx, hw ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = selectedHwIdx[idx] == true,
                                    onCheckedChange = { selectedHwIdx[idx] = it }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${hw.subject}: ${hw.title}", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "Срок: ${NeoDateUtils.formatDateRu(hw.dueEpochMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val chosenLessons = parsed.lessons.filterIndexed { i, _ -> selectedLessonIdx[i] == true }
                                val chosenHw = parsed.homework.filterIndexed { i, _ -> selectedHwIdx[i] == true }
                                onCommitImport(chosenLessons, chosenHw)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Сохранить в NEO LIFE")
                        }
                        OutlinedButton(onClick = onDismissImport, shape = RoundedCornerShape(12.dp)) {
                            Text("Отмена")
                        }
                    }
                }
            }
        }

        // Honest portal status cards
        SchoolPortalType.entries.forEach { portal ->
            val report = remember(portal) { portalConnector.getReport(portal) }
            NeoGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.CloudOff, contentDescription = null, tint = neo.warning)
                        Column {
                            Text(portal.title, style = MaterialTheme.typography.titleMedium)
                            Text(portal.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    NeoStatusPill(report.statusBadgeRu, neo.warningContainer, neo.warning)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = report.honestExplanationRu,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
