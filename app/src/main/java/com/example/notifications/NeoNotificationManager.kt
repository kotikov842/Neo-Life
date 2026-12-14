package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CalendarEventItem
import com.example.data.HabitItem
import com.example.data.HomeworkItem
import com.example.data.Lesson
import com.example.data.TaskItem
import com.example.data.TaskStatus
import com.example.data.UserProfile
import java.util.Calendar

object NeoNotificationChannels {
    const val CHANNEL_LESSONS = "neo_lessons"
    const val CHANNEL_HOMEWORK = "neo_homework"
    const val CHANNEL_TASKS = "neo_tasks"
    const val CHANNEL_HABITS = "neo_habits"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channels = listOf(
                NotificationChannel(CHANNEL_LESSONS, "Уроки и расписание", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_HOMEWORK, "Домашние задания и дедлайны", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_TASKS, "Задачи и события", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_HABITS, "Привычки", NotificationManager.IMPORTANCE_DEFAULT)
            )
            channels.forEach { nm.createNotificationChannel(it) }
        }
    }
}

class NeoReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NeoNotificationChannels.ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val title = intent.getStringExtra("title") ?: "NEO LIFE"
        val body = intent.getStringExtra("body") ?: "Запланированное напоминание"
        val channel = intent.getStringExtra("channel") ?: NeoNotificationChannels.CHANNEL_TASKS
        val notifId = intent.getIntExtra("notif_id", title.hashCode())

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingOpen)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }
}

class NeoNotificationScheduler(private val context: Context) {

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun syncReminders(
        profile: UserProfile?,
        lessons: List<Lesson>,
        homework: List<HomeworkItem>,
        tasks: List<TaskItem>,
        habits: List<HabitItem>,
        events: List<CalendarEventItem>
    ) {
        NeoNotificationChannels.ensureChannels(context)
        if (!hasNotificationPermission() || profile == null) return

        val now = System.currentTimeMillis()
        val leadMillis = profile.reminderLeadMinutes.coerceIn(0, 180) * 60_000L

        if (profile.notifyHomework || profile.notifyDeadlines) {
            homework.filter { !it.completed && it.reminderEnabled && it.dueEpochMillis > now }
                .take(10)
                .forEach { hw ->
                    val triggerAt = (hw.dueEpochMillis - leadMillis).coerceAtLeast(now + 60_000L)
                    scheduleAlarm(
                        requestCode = ("hw_" + hw.id).hashCode(),
                        triggerAtMillis = triggerAt,
                        title = "ДЗ: ${hw.subject}",
                        body = hw.title,
                        channel = NeoNotificationChannels.CHANNEL_HOMEWORK
                    )
                }
        }

        if (profile.notifyTasks || profile.notifyDeadlines) {
            tasks.filter { it.status != TaskStatus.DONE.name && it.reminderEnabled && it.dueEpochMillis > now }
                .take(10)
                .forEach { task ->
                    val triggerAt = (task.dueEpochMillis - leadMillis).coerceAtLeast(now + 60_000L)
                    scheduleAlarm(
                        requestCode = ("task_" + task.id).hashCode(),
                        triggerAtMillis = triggerAt,
                        title = "Задача: ${task.title}",
                        body = "Не забудьте выполнить задачу вовремя",
                        channel = NeoNotificationChannels.CHANNEL_TASKS
                    )
                }
        }

        if (profile.notifyEvents) {
            events.filter { it.reminderEnabled && it.startEpochMillis > now }
                .take(10)
                .forEach { ev ->
                    val triggerAt = (ev.startEpochMillis - leadMillis).coerceAtLeast(now + 60_000L)
                    scheduleAlarm(
                        requestCode = ("event_" + ev.id).hashCode(),
                        triggerAtMillis = triggerAt,
                        title = "Событие: ${ev.title}",
                        body = ev.description.ifBlank { "Скоро начнётся запланированное событие" },
                        channel = NeoNotificationChannels.CHANNEL_TASKS
                    )
                }
        }

        if (profile.notifyHabits) {
            habits.filter { it.reminderMinutes >= 0 }.take(8).forEach { habit ->
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, habit.reminderMinutes / 60)
                    set(Calendar.MINUTE, habit.reminderMinutes % 60)
                    set(Calendar.SECOND, 0)
                    if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
                }
                scheduleAlarm(
                    requestCode = ("habit_" + habit.id).hashCode(),
                    triggerAtMillis = cal.timeInMillis,
                    title = "Привычка: ${habit.title}",
                    body = "Отметьте выполнение сегодня, чтобы сохранить серию!",
                    channel = NeoNotificationChannels.CHANNEL_HABITS
                )
            }
        }

        if (profile.notifyLessons) {
            val todayCalDay = Calendar.getInstance()
            val todayMon1 = when (todayCalDay.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> 1
                Calendar.TUESDAY -> 2
                Calendar.WEDNESDAY -> 3
                Calendar.THURSDAY -> 4
                Calendar.FRIDAY -> 5
                Calendar.SATURDAY -> 6
                else -> 7
            }
            lessons.filter { it.dayOfWeek == todayMon1 && it.status != "CANCELLED" }.forEach { lesson ->
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, lesson.startMinutes / 60)
                    set(Calendar.MINUTE, lesson.startMinutes % 60)
                    set(Calendar.SECOND, 0)
                }
                val triggerAt = cal.timeInMillis - leadMillis
                if (triggerAt > now) {
                    scheduleAlarm(
                        requestCode = ("lesson_" + lesson.id).hashCode(),
                        triggerAtMillis = triggerAt,
                        title = "Скоро урок: ${lesson.subject}",
                        body = if (lesson.room.isNotBlank()) "Кабинет ${lesson.room}" else "Подготовьтесь к занятию",
                        channel = NeoNotificationChannels.CHANNEL_LESSONS
                    )
                }
            }
        }
    }

    fun scheduleReminder(
        id: Int,
        title: String,
        message: String,
        triggerAtMillis: Long,
        channel: String = NeoNotificationChannels.CHANNEL_TASKS
    ) {
        NeoNotificationChannels.ensureChannels(context)
        if (!hasNotificationPermission()) return
        val now = System.currentTimeMillis()
        if (triggerAtMillis <= now) return
        scheduleAlarm(
            requestCode = id,
            triggerAtMillis = triggerAtMillis,
            title = title,
            body = message,
            channel = channel
        )
    }

    private fun scheduleAlarm(
        requestCode: Int,
        triggerAtMillis: Long,
        title: String,
        body: String,
        channel: String
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, NeoReminderReceiver::class.java).apply {
            putExtra("title", title)
            putExtra("body", body)
            putExtra("channel", channel)
            putExtra("notif_id", requestCode)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // Uses inexact power-friendly alarm (zero restricted exact-alarm permissions needed)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
    }
}
