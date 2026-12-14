package com.example.school

import com.example.ai.ParsedDiaryImport
import com.example.data.HomeworkItem
import com.example.data.Lesson
import com.example.data.NeoDateUtils
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Parses real user-exported schedule & homework files (JSON, CSV, ICS) into NEO LIFE entities.
 * Fully compliant with Google Play policies (no unauthorized scraping or notification snooping).
 */
object SchoolScheduleImportParser {

    fun parseFile(fileName: String, rawContent: String): Result<ParsedDiaryImport> = runCatching {
        val trimmed = rawContent.trim()
        require(trimmed.isNotEmpty()) { "Файл пуст." }
        val lower = fileName.lowercase()
        when {
            lower.endsWith(".ics") || trimmed.contains("BEGIN:VCALENDAR") -> parseIcs(trimmed)
            lower.endsWith(".json") || trimmed.startsWith("{") || trimmed.startsWith("[") -> parseJson(trimmed)
            else -> parseCsv(trimmed)
        }
    }

    private fun parseJson(text: String): ParsedDiaryImport {
        val lessons = mutableListOf<Lesson>()
        val homework = mutableListOf<HomeworkItem>()
        val now = System.currentTimeMillis()

        if (text.startsWith("[")) {
            val arr = JSONArray(text)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseLessonJsonObject(obj)?.let(lessons::add)
            }
        } else {
            val root = JSONObject(text)
            root.optJSONArray("lessons")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { parseLessonJsonObject(it)?.let(lessons::add) }
                }
            }
            root.optJSONArray("schedule")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { parseLessonJsonObject(it)?.let(lessons::add) }
                }
            }
            root.optJSONArray("homework")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val subject = o.optString("subject").trim()
                    val title = o.optString("title", o.optString("text")).trim()
                    if (subject.isNotEmpty() && title.isNotEmpty()) {
                        val due = o.optLong("dueEpochMillis", now + 86_400_000L)
                        homework.add(
                            HomeworkItem(
                                subject = subject.take(100),
                                title = title.take(160),
                                description = o.optString("description").take(1000),
                                dueEpochMillis = due.coerceAtLeast(0L),
                                completed = o.optBoolean("completed", false),
                                reminderEnabled = true
                            )
                        )
                    }
                }
            }
        }

        return ParsedDiaryImport(
            lessons = lessons,
            homework = homework,
            noteSummary = "Импорт JSON: уроков ${lessons.size}, ДЗ ${homework.size}"
        )
    }

    private fun parseLessonJsonObject(o: JSONObject): Lesson? {
        val subject = o.optString("subject", o.optString("title")).trim()
        if (subject.isEmpty()) return null
        val day = parseDayOfWeek(o.optString("dayOfWeek", o.optString("day", "1")))
        val startMin = if (o.has("startMinutes")) {
            o.optInt("startMinutes", 510)
        } else {
            parseTimeToMinutes(o.optString("startTime", o.optString("start", "08:30")), 510)
        }
        val endMin = if (o.has("endMinutes")) {
            o.optInt("endMinutes", startMin + 45)
        } else {
            parseTimeToMinutes(o.optString("endTime", o.optString("end", "")), startMin + 45)
        }.coerceAtLeast(startMin + 15).coerceAtMost(1440)

        return Lesson(
            subject = subject.take(100),
            dayOfWeek = day,
            startMinutes = startMin.coerceIn(0, 1425),
            endMinutes = endMin,
            room = o.optString("room", o.optString("cabinet")).trim().take(40),
            teacher = o.optString("teacher").trim().take(100),
            status = "ACTIVE"
        )
    }

    /**
     * Supports flexible CSV rows:
     * Day;Start;End;Subject;Room;Teacher
     * or Homework rows starting with "HW;" / "ДЗ;" -> ДЗ;Subject;Title;YYYY-MM-DD
     */
    private fun parseCsv(text: String): ParsedDiaryImport {
        val lessons = mutableListOf<Lesson>()
        val homework = mutableListOf<HomeworkItem>()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        for (line in lines) {
            val delimiter = if (line.count { it == ';' } >= line.count { it == ',' }) ';' else ','
            val cols = line.split(delimiter).map { it.trim().trim('"') }
            if (cols.size < 3) continue
            val firstLower = cols[0].lowercase()
            // Skip header row
            if (firstLower == "day" || firstLower == "день" || firstLower == "dayofweek" || firstLower == "предмет") {
                continue
            }

            if (firstLower == "hw" || firstLower == "дз" || firstLower == "homework") {
                val subj = cols.getOrNull(1).orEmpty().trim()
                val title = cols.getOrNull(2).orEmpty().trim()
                if (subj.isNotEmpty() && title.isNotEmpty()) {
                    val dueStr = cols.getOrNull(3).orEmpty().trim()
                    val dueMillis = runCatching { dateFmt.parse(dueStr)?.time }.getOrNull()
                        ?: (System.currentTimeMillis() + 86_400_000L)
                    homework.add(
                        HomeworkItem(
                            subject = subj.take(100),
                            title = title.take(160),
                            description = cols.getOrNull(4).orEmpty().trim().take(1000),
                            dueEpochMillis = dueMillis,
                            completed = false,
                            reminderEnabled = true
                        )
                    )
                }
                continue
            }

            val day = parseDayOfWeek(cols[0])
            val startMin = parseTimeToMinutes(cols.getOrNull(1).orEmpty(), 510)
            val endMin = parseTimeToMinutes(cols.getOrNull(2).orEmpty(), startMin + 45)
                .coerceAtLeast(startMin + 15)
                .coerceAtMost(1440)
            val subject = cols.getOrNull(3).orEmpty().trim()
            if (subject.isEmpty()) continue
            lessons.add(
                Lesson(
                    subject = subject.take(100),
                    dayOfWeek = day,
                    startMinutes = startMin.coerceIn(0, 1425),
                    endMinutes = endMin,
                    room = cols.getOrNull(4).orEmpty().trim().take(40),
                    teacher = cols.getOrNull(5).orEmpty().trim().take(100),
                    status = "ACTIVE"
                )
            )
        }

        return ParsedDiaryImport(
            lessons = lessons,
            homework = homework,
            noteSummary = "Импорт CSV: уроков ${lessons.size}, ДЗ ${homework.size}"
        )
    }

    /**
     * Parses standard .ics iCalendar VEVENT blocks into lessons.
     */
    private fun parseIcs(text: String): ParsedDiaryImport {
        val lessons = mutableListOf<Lesson>()
        val events = text.split("BEGIN:VEVENT").drop(1)
        val dtFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US)

        for (rawEvent in events) {
            val block = rawEvent.substringBefore("END:VEVENT")
            var summary = ""
            var location = ""
            var dtStart: Calendar? = null
            var dtEnd: Calendar? = null

            block.lines().forEach { line ->
                val clean = line.trim()
                when {
                    clean.startsWith("SUMMARY") -> summary = clean.substringAfter(':').trim()
                    clean.startsWith("LOCATION") -> location = clean.substringAfter(':').trim()
                    clean.startsWith("DTSTART") -> {
                        val value = clean.substringAfter(':').trim().removeSuffix("Z")
                        runCatching { dtFmt.parse(value) }.getOrNull()?.let { d ->
                            dtStart = Calendar.getInstance().apply { time = d }
                        }
                    }
                    clean.startsWith("DTEND") -> {
                        val value = clean.substringAfter(':').trim().removeSuffix("Z")
                        runCatching { dtFmt.parse(value) }.getOrNull()?.let { d ->
                            dtEnd = Calendar.getInstance().apply { time = d }
                        }
                    }
                }
            }

            if (summary.isNotBlank() && dtStart != null) {
                val startCal = dtStart!!
                val startMin = startCal.get(Calendar.HOUR_OF_DAY) * 60 + startCal.get(Calendar.MINUTE)
                val endMin = dtEnd?.let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
                    ?.coerceAtLeast(startMin + 15)
                    ?.coerceAtMost(1440)
                    ?: (startMin + 45).coerceAtMost(1440)
                lessons.add(
                    Lesson(
                        subject = summary.take(100),
                        dayOfWeek = NeoDateUtils.dayOfWeekMon1FromMillis(startCal.timeInMillis),
                        startMinutes = startMin.coerceIn(0, 1425),
                        endMinutes = endMin,
                        room = location.take(40),
                        teacher = "",
                        status = "ACTIVE"
                    )
                )
            }
        }

        return ParsedDiaryImport(
            lessons = lessons,
            homework = emptyList(),
            noteSummary = "Импорт ICS календаря: уроков ${lessons.size}"
        )
    }

    fun parseDayOfWeek(raw: String): Int {
        val clean = raw.trim().lowercase()
        clean.toIntOrNull()?.let { if (it in 1..7) return it }
        return when {
            clean.startsWith("пн") || clean.startsWith("понед") || clean.startsWith("mon") -> 1
            clean.startsWith("вт") || clean.startsWith("втор") || clean.startsWith("tue") -> 2
            clean.startsWith("ср") || clean.startsWith("сред") || clean.startsWith("wed") -> 3
            clean.startsWith("чт") || clean.startsWith("четв") || clean.startsWith("thu") -> 4
            clean.startsWith("пт") || clean.startsWith("пятн") || clean.startsWith("fri") -> 5
            clean.startsWith("сб") || clean.startsWith("субб") || clean.startsWith("sat") -> 6
            clean.startsWith("вс") || clean.startsWith("воск") || clean.startsWith("sun") -> 7
            else -> NeoDateUtils.currentDayOfWeekMon1()
        }
    }

    fun parseTimeToMinutes(raw: String, fallback: Int): Int {
        val m = Regex("(\\d{1,2})[:.](\\d{2})").find(raw) ?: return fallback
        val h = m.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return fallback
        val min = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: return fallback
        return h * 60 + min
    }
}
