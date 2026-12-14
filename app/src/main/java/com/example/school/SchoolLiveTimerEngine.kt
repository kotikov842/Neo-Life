package com.example.school

import androidx.compose.runtime.Immutable
import com.example.data.Lesson

enum class SchoolLivePhase {
    IN_LESSON,
    ON_BREAK,
    BEFORE_SCHOOL,
    AFTER_SCHOOL,
    NO_LESSONS_TODAY
}

@Immutable
data class SchoolLiveStatus(
    val phase: SchoolLivePhase,
    val currentLesson: Lesson? = null,
    val nextLesson: Lesson? = null,
    val previousLesson: Lesson? = null,
    val secondsRemaining: Int = 0,
    val progressFraction: Float = 0f,
    val remainingLessonsCount: Int = 0,
    val totalActiveLessonsToday: Int = 0
)

object SchoolLiveTimerEngine {

    fun evaluate(
        lessons: List<Lesson>,
        dayOfWeekMon1: Int,
        currentSecondsOfDay: Int
    ): SchoolLiveStatus {
        val activeToday = lessons
            .filter { it.dayOfWeek == dayOfWeekMon1 && it.status != "CANCELLED" }
            .sortedBy { it.startMinutes }

        if (activeToday.isEmpty()) {
            return SchoolLiveStatus(phase = SchoolLivePhase.NO_LESSONS_TODAY)
        }

        val total = activeToday.size

        // 1. Check if inside an active lesson right now
        val currentIdx = activeToday.indexOfFirst { lesson ->
            val startSec = lesson.startMinutes * 60
            val endSec = lesson.endMinutes * 60
            currentSecondsOfDay in startSec until endSec
        }
        if (currentIdx >= 0) {
            val cur = activeToday[currentIdx]
            val startSec = cur.startMinutes * 60
            val endSec = cur.endMinutes * 60
            val duration = (endSec - startSec).coerceAtLeast(1)
            val elapsed = (currentSecondsOfDay - startSec).coerceIn(0, duration)
            val remaining = (endSec - currentSecondsOfDay).coerceAtLeast(0)
            val next = activeToday.getOrNull(currentIdx + 1)
            val remainingCount = (total - currentIdx - 1).coerceAtLeast(0)
            return SchoolLiveStatus(
                phase = SchoolLivePhase.IN_LESSON,
                currentLesson = cur,
                nextLesson = next,
                secondsRemaining = remaining,
                progressFraction = elapsed.toFloat() / duration.toFloat(),
                remainingLessonsCount = remainingCount,
                totalActiveLessonsToday = total
            )
        }

        // 2. Check if before the very first lesson
        val first = activeToday.first()
        val firstStartSec = first.startMinutes * 60
        if (currentSecondsOfDay < firstStartSec) {
            return SchoolLiveStatus(
                phase = SchoolLivePhase.BEFORE_SCHOOL,
                nextLesson = first,
                secondsRemaining = (firstStartSec - currentSecondsOfDay).coerceAtLeast(0),
                progressFraction = 0f,
                remainingLessonsCount = total,
                totalActiveLessonsToday = total
            )
        }

        // 3. Check if on a break between two lessons
        val nextIdx = activeToday.indexOfFirst { it.startMinutes * 60 > currentSecondsOfDay }
        if (nextIdx > 0) {
            val prev = activeToday[nextIdx - 1]
            val next = activeToday[nextIdx]
            val breakStartSec = prev.endMinutes * 60
            val breakEndSec = next.startMinutes * 60
            val breakDuration = (breakEndSec - breakStartSec).coerceAtLeast(1)
            val elapsed = (currentSecondsOfDay - breakStartSec).coerceIn(0, breakDuration)
            val remaining = (breakEndSec - currentSecondsOfDay).coerceAtLeast(0)
            return SchoolLiveStatus(
                phase = SchoolLivePhase.ON_BREAK,
                previousLesson = prev,
                nextLesson = next,
                secondsRemaining = remaining,
                progressFraction = elapsed.toFloat() / breakDuration.toFloat(),
                remainingLessonsCount = total - nextIdx,
                totalActiveLessonsToday = total
            )
        }

        // 4. All lessons for today are finished
        return SchoolLiveStatus(
            phase = SchoolLivePhase.AFTER_SCHOOL,
            previousLesson = activeToday.last(),
            secondsRemaining = 0,
            progressFraction = 1f,
            remainingLessonsCount = 0,
            totalActiveLessonsToday = total
        )
    }
}
