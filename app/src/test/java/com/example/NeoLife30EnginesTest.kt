package com.example

import com.example.ai.AutoModelRouter
import com.example.ai.GeminiModelCatalog
import com.example.ai.MemoryCommandIntent
import com.example.ai.NeoMemoryEngine
import com.example.data.Lesson
import com.example.data.MemoryCategory
import com.example.data.MemoryFact
import com.example.data.StudyMode
import com.example.data.UserProfile
import com.example.school.SchoolLivePhase
import com.example.school.SchoolLiveTimerEngine
import com.example.school.SchoolScheduleImportParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NeoLife30EnginesTest {

    // --- 1. AutoModelRouter tests ---

    @Test
    fun `manual model selection is never overridden by auto router`() {
        val profile = UserProfile(
            autoModelRouting = false,
            manualModelId = GeminiModelCatalog.MODEL_FLASH_38,
            visionModelId = GeminiModelCatalog.MODEL_HYDROGEN
        )
        val decision = AutoModelRouter.resolveModel(
            profile = profile,
            userPrompt = "Реши интеграл пошагово",
            studyMode = StudyMode.SOLVER,
            hasImages = true,
            hasDocuments = false,
            isHomeworkAgent = true
        )
        assertTrue(decision.isManualSelection)
        assertEquals(GeminiModelCatalog.MODEL_FLASH_38, decision.model.id)
    }

    @Test
    fun `auto router picks vision model for images and documents`() {
        val profile = UserProfile(
            autoModelRouting = true,
            visionModelId = GeminiModelCatalog.MODEL_HYDROGEN
        )
        val imgDecision = AutoModelRouter.resolveModel(
            profile = profile,
            userPrompt = "Что на фото?",
            studyMode = StudyMode.GENERAL,
            hasImages = true,
            hasDocuments = false,
            isHomeworkAgent = false
        )
        assertFalse(imgDecision.isManualSelection)
        assertEquals(GeminiModelCatalog.MODEL_HYDROGEN, imgDecision.model.id)
        assertTrue(imgDecision.reasonRu.contains("фото"))
    }

    @Test
    fun `auto router picks homework model for homework agent`() {
        val profile = UserProfile(
            autoModelRouting = true,
            homeworkModelId = GeminiModelCatalog.MODEL_FLASH_38
        )
        val decision = AutoModelRouter.resolveModel(
            profile = profile,
            userPrompt = "Помоги с задачей",
            studyMode = StudyMode.HOMEWORK,
            hasImages = false,
            hasDocuments = false,
            isHomeworkAgent = true
        )
        assertEquals(GeminiModelCatalog.MODEL_FLASH_38, decision.model.id)
    }

    @Test
    fun `auto router picks flash lite for short casual prompt`() {
        val profile = UserProfile(autoModelRouting = true)
        val decision = AutoModelRouter.resolveModel(
            profile = profile,
            userPrompt = "Привет, как дела?",
            studyMode = StudyMode.GENERAL,
            hasImages = false,
            hasDocuments = false,
            isHomeworkAgent = false
        )
        assertEquals(GeminiModelCatalog.MODEL_FLASH_LITE, decision.model.id)
    }

    @Test
    fun `auto router picks complex model for STEM keywords or solver mode`() {
        val profile = UserProfile(
            autoModelRouting = true,
            complexModelId = GeminiModelCatalog.MODEL_HYDROGEN
        )
        val decision = AutoModelRouter.resolveModel(
            profile = profile,
            userPrompt = "Докажи теорему и найди производную функции",
            studyMode = StudyMode.GENERAL,
            hasImages = false,
            hasDocuments = false,
            isHomeworkAgent = false
        )
        assertEquals(GeminiModelCatalog.MODEL_HYDROGEN, decision.model.id)
        assertTrue(decision.reasonRu.contains("сложная"))
    }

    // --- 2. NeoMemoryEngine tests ---

    @Test
    fun `memory engine blocks passwords tokens and card numbers`() {
        assertTrue(NeoMemoryEngine.containsSensitiveSecret("Мой пароль от дневника qwerty123"))
        assertTrue(NeoMemoryEngine.containsSensitiveSecret("API key sk-abc1234567890xyz"))
        assertTrue(NeoMemoryEngine.containsSensitiveSecret("Номер карты 4276 3800 1234 5678"))
        assertFalse(NeoMemoryEngine.containsSensitiveSecret("Я учусь в 10 классе и готовлюсь к ЕГЭ по физике"))
    }

    @Test
    fun `memory engine detects remember command and blocks secret remember`() {
        val intent = NeoMemoryEngine.detectDirectCommand(
            userText = "Запомни, что я готовлюсь к ЕГЭ по математике и люблю краткие объяснения",
            existingFacts = emptyList()
        )
        assertTrue(intent is MemoryCommandIntent.RememberProposal)
        val proposal = (intent as MemoryCommandIntent.RememberProposal).proposal
        assertEquals("command", proposal.source)
        assertTrue(proposal.content.contains("ЕГЭ по математике"))

        val blocked = NeoMemoryEngine.detectDirectCommand(
            userText = "Запомни мой пароль 12345678",
            existingFacts = emptyList()
        )
        assertNull(blocked)
    }

    @Test
    fun `memory engine detects forget command and matches existing facts`() {
        val facts = listOf(
            MemoryFact(id = "1", category = MemoryCategory.LEARNING_PREFS.name, content = "Готовлюсь к ЕГЭ по физике"),
            MemoryFact(id = "2", category = MemoryCategory.INTERESTS.name, content = "Играю в шахматы")
        )
        val intent = NeoMemoryEngine.detectDirectCommand(
            userText = "Больше не учитывай физике",
            existingFacts = facts
        )
        assertTrue(intent is MemoryCommandIntent.ForgetMatches)
        val matches = (intent as MemoryCommandIntent.ForgetMatches).matchingFacts
        assertEquals(1, matches.size)
        assertEquals("1", matches.first().id)
    }

    @Test
    fun `memory engine deduplicates and selectively injects context`() {
        val existing = listOf(
            MemoryFact(id = "1", category = MemoryCategory.COMMUNICATION_PREFS.name, content = "Отвечай кратко и по делу"),
            MemoryFact(id = "2", category = MemoryCategory.PROJECTS.name, content = "Делаю школьный проект по робототехнике")
        )
        assertTrue(NeoMemoryEngine.isDuplicateFact("отвечай кратко и по делу!", existing))
        assertFalse(NeoMemoryEngine.isDuplicateFact("Занимаюсь плаванием по средам", existing))

        val disabledBlock = NeoMemoryEngine.buildSelectiveMemoryBlock(existing, "помоги", StudyMode.GENERAL, false)
        assertEquals("", disabledBlock)

        val enabledBlock = NeoMemoryEngine.buildSelectiveMemoryBlock(existing, "помоги с робототехникой", StudyMode.TEACHER, true)
        assertTrue(enabledBlock.contains("Отвечай кратко"))
        assertTrue(enabledBlock.contains("робототехнике"))
    }

    // --- 3. SchoolLiveTimerEngine tests ---

    @Test
    fun `school live timer evaluates all phases and ignores cancelled lessons`() {
        val lessons = listOf(
            Lesson(id = "l1", subject = "Алгебра", dayOfWeek = 1, startMinutes = 8 * 60 + 30, endMinutes = 9 * 60 + 15, status = "ACTIVE"),
            Lesson(id = "l2", subject = "Физика", dayOfWeek = 1, startMinutes = 9 * 60 + 25, endMinutes = 10 * 60 + 10, status = "ACTIVE"),
            Lesson(id = "l3", subject = "История", dayOfWeek = 1, startMinutes = 10 * 60 + 20, endMinutes = 11 * 60 + 5, status = "CANCELLED")
        )

        // Before school: 08:00:00
        val before = SchoolLiveTimerEngine.evaluate(lessons, 1, 8 * 3600)
        assertEquals(SchoolLivePhase.BEFORE_SCHOOL, before.phase)
        assertEquals("Алгебра", before.nextLesson?.subject)
        assertEquals(30 * 60, before.secondsRemaining)
        assertEquals(2, before.totalActiveLessonsToday)

        // In lesson 1: 08:45:00 (15 min elapsed of 45 min, 30 min remaining)
        val inLesson = SchoolLiveTimerEngine.evaluate(lessons, 1, 8 * 3600 + 45 * 60)
        assertEquals(SchoolLivePhase.IN_LESSON, inLesson.phase)
        assertEquals("Алгебра", inLesson.currentLesson?.subject)
        assertEquals("Физика", inLesson.nextLesson?.subject)
        assertEquals(30 * 60, inLesson.secondsRemaining)
        assertEquals(1, inLesson.remainingLessonsCount)
        assertEquals(1f / 3f, inLesson.progressFraction, 0.01f)

        // On break: 09:20:00 (5 min into 10-min break)
        val onBreak = SchoolLiveTimerEngine.evaluate(lessons, 1, 9 * 3600 + 20 * 60)
        assertEquals(SchoolLivePhase.ON_BREAK, onBreak.phase)
        assertEquals("Алгебра", onBreak.previousLesson?.subject)
        assertEquals("Физика", onBreak.nextLesson?.subject)
        assertEquals(5 * 60, onBreak.secondsRemaining)
        assertEquals(0.5f, onBreak.progressFraction, 0.01f)

        // After school: 10:30:00 (История is CANCELLED so day is done!)
        val after = SchoolLiveTimerEngine.evaluate(lessons, 1, 10 * 3600 + 30 * 60)
        assertEquals(SchoolLivePhase.AFTER_SCHOOL, after.phase)
        assertEquals(0, after.remainingLessonsCount)

        // Day with no lessons: Sunday (7)
        val empty = SchoolLiveTimerEngine.evaluate(lessons, 7, 10 * 3600)
        assertEquals(SchoolLivePhase.NO_LESSONS_TODAY, empty.phase)
    }

    // --- 4. SchoolScheduleImportParser tests ---

    @Test
    fun `schedule parser parses JSON lessons and homework`() {
        val json = """
            {
              "lessons": [
                {"dayOfWeek": "Пн", "startTime": "08:30", "endTime": "09:15", "subject": "Алгебра", "room": "204"},
                {"dayOfWeek": "2", "startTime": "09:25", "endTime": "10:10", "subject": "Физика", "room": "301"}
              ],
              "homework": [
                {"subject": "Алгебра", "title": "№ 412, 415"}
              ]
            }
        """.trimIndent()
        val parsed = SchoolScheduleImportParser.parseFile("schedule.json", json).getOrNull()
        assertNotNull(parsed)
        assertEquals(2, parsed!!.lessons.size)
        assertEquals(1, parsed.lessons[0].dayOfWeek)
        assertEquals(510, parsed.lessons[0].startMinutes)
        assertEquals("204", parsed.lessons[0].room)
        assertEquals(1, parsed.homework.size)
        assertEquals("№ 412, 415", parsed.homework[0].title)
    }

    @Test
    fun `schedule parser parses CSV with lessons and ДЗ rows`() {
        val csv = """
            День;Начало;Конец;Предмет;Кабинет;Учитель
            Пн;08:30;09:15;Русский язык;105;Иванова Е.А.
            ДЗ;Русский язык;Упр. 88;2026-12-20;Подчеркнуть орфограммы
        """.trimIndent()
        val parsed = SchoolScheduleImportParser.parseFile("diary.csv", csv).getOrNull()
        assertNotNull(parsed)
        assertEquals(1, parsed!!.lessons.size)
        assertEquals("Русский язык", parsed.lessons[0].subject)
        assertEquals("105", parsed.lessons[0].room)
        assertEquals(1, parsed.homework.size)
        assertEquals("Упр. 88", parsed.homework[0].title)
    }

    @Test
    fun `schedule parser parses ICS calendar events`() {
        val ics = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            SUMMARY:Информатика
            LOCATION:Каб. 402
            DTSTART:20261214T102000
            DTEND:20261214T110500
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val parsed = SchoolScheduleImportParser.parseFile("school.ics", ics).getOrNull()
        assertNotNull(parsed)
        assertEquals(1, parsed!!.lessons.size)
        assertEquals("Информатика", parsed.lessons[0].subject)
        assertEquals("Каб. 402", parsed.lessons[0].room)
        assertEquals(10 * 60 + 20, parsed.lessons[0].startMinutes)
        assertEquals(11 * 60 + 5, parsed.lessons[0].endMinutes)
    }
}
