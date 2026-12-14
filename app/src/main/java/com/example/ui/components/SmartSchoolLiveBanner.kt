package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.data.Lesson
import com.example.data.NeoDateUtils
import com.example.school.SchoolLivePhase
import com.example.school.SchoolLiveTimerEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNeoColors
import kotlinx.coroutines.delay

/**
 * Isolated leaf-level live timer card for Smart School.
 * Ticks every second ONLY inside this composable so parent lists/screens never recompose (120 Hz safe).
 */
@Composable
fun SmartSchoolLiveBanner(
    lessons: List<Lesson>,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val neo = LocalNeoColors.current
    var currentSeconds by remember { mutableIntStateOf(NeoDateUtils.currentSecondsOfDay()) }
    var todayDay by remember { mutableIntStateOf(NeoDateUtils.currentDayOfWeekMon1()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            currentSeconds = NeoDateUtils.currentSecondsOfDay()
            val d = NeoDateUtils.currentDayOfWeekMon1()
            if (d != todayDay) todayDay = d
        }
    }

    val status = remember(lessons, todayDay, currentSeconds) {
        SchoolLiveTimerEngine.evaluate(
            lessons = lessons,
            dayOfWeekMon1 = todayDay,
            currentSecondsOfDay = currentSeconds
        )
    }

    NeoGlassCard(
        modifier = modifier,
        accentBorder = status.phase == SchoolLivePhase.IN_LESSON,
        aiAccent = status.phase == SchoolLivePhase.ON_BREAK,
        onClick = onClick
    ) {
        when (status.phase) {
            SchoolLivePhase.IN_LESSON -> {
                val cur = status.currentLesson!!
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoStatusPill(
                        text = "ИДЁТ УРОК",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "До звонка: ${NeoDateUtils.formatCountdownSeconds(status.secondsRemaining)}",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(cur.subject, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = buildString {
                        append("${NeoDateUtils.formatMinutes(cur.startMinutes)}–${NeoDateUtils.formatMinutes(cur.endMinutes)}")
                        if (cur.room.isNotBlank()) append(" • Каб. ${cur.room}")
                        if (cur.teacher.isNotBlank()) append(" • ${cur.teacher}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { status.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                val next = status.nextLesson
                Text(
                    text = if (next != null) {
                        "Далее: ${next.subject} в ${NeoDateUtils.formatMinutes(next.startMinutes)}" +
                            (if (next.room.isNotBlank()) " (каб. ${next.room})" else "") +
                            " • Осталось уроков: ${status.remainingLessonsCount}"
                    } else {
                        "Это последний урок на сегодня"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SchoolLivePhase.ON_BREAK -> {
                val next = status.nextLesson!!
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoStatusPill(
                        text = "ПЕРЕМЕНА",
                        containerColor = neo.warningContainer,
                        contentColor = neo.warning
                    )
                    Text(
                        text = "До урока: ${NeoDateUtils.formatCountdownSeconds(status.secondsRemaining)}",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = neo.warning
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Следующий: ${next.subject}", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = buildString {
                        append("Начало в ${NeoDateUtils.formatMinutes(next.startMinutes)}")
                        if (next.room.isNotBlank()) append(" • Каб. ${next.room}")
                        append(" • Осталось уроков: ${status.remainingLessonsCount}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { status.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50)),
                    color = neo.warning,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            SchoolLivePhase.BEFORE_SCHOOL -> {
                val first = status.nextLesson!!
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoStatusPill(
                        text = "ДО НАЧАЛА УРОКОВ",
                        containerColor = neo.infoContainer,
                        contentColor = neo.info
                    )
                    Text(
                        text = NeoDateUtils.formatCountdownSeconds(status.secondsRemaining),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = neo.info
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Первый урок: ${first.subject}", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Начало в ${NeoDateUtils.formatMinutes(first.startMinutes)}" +
                        (if (first.room.isNotBlank()) " • Каб. ${first.room}" else "") +
                        " • Всего уроков сегодня: ${status.totalActiveLessonsToday}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SchoolLivePhase.AFTER_SCHOOL -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Уроки на сегодня завершены", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Пройдено уроков: ${status.totalActiveLessonsToday}. Отличное время для ДЗ и отдыха.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    NeoStatusPill(
                        text = "Готово",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                }
            }

            SchoolLivePhase.NO_LESSONS_TODAY -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Сегодня уроков в расписании нет", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Добавьте расписание вручную или импортируйте скриншот из «Моя школа. Дневник».",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
