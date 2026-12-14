package com.example.ai

import com.example.data.MemoryCategory
import com.example.data.MemoryFact
import com.example.data.PendingMemoryProposal
import com.example.data.StudyMode
import java.util.UUID

sealed interface MemoryCommandIntent {
    data class RememberProposal(val proposal: PendingMemoryProposal) : MemoryCommandIntent
    data class ForgetMatches(val query: String, val matchingFacts: List<MemoryFact>) : MemoryCommandIntent
}

object NeoMemoryEngine {

    private val sensitivePatterns = listOf(
        Regex("парол[ьяеи]|password|passwd|пин[- ]?код|pin[- ]?code", RegexOption.IGNORE_CASE),
        Regex("api[_-]?key|secret[_-]?key|bearer\\s+[a-z0-9._-]+|sk-[a-z0-9]{10,}|aiza[0-9a-z_-]{20,}", RegexOption.IGNORE_CASE),
        Regex("токен|access[_-]?token|refresh[_-]?token|секретн(ый|ая)\\s+ключ", RegexOption.IGNORE_CASE),
        Regex("\\b(?:\\d[ -]*?){13,19}\\b"), // Bank card-like numbers
        Regex("снилс|паспорт\\s+\\d{4}|cvv|cvc|госуслуг[иа].*парол", RegexOption.IGNORE_CASE)
    )

    private val rememberPrefixes = listOf(
        "запомни, что ",
        "запомни что ",
        "запомни: ",
        "запомни ",
        "учитывай, что ",
        "учитывай что "
    )

    private val forgetPrefixes = listOf(
        "больше не учитывай ",
        "не учитывай больше ",
        "забудь, что ",
        "забудь что ",
        "забудь про ",
        "забудь ",
        "удали из памяти "
    )

    fun containsSensitiveSecret(text: String): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return false
        return sensitivePatterns.any { it.containsMatchIn(cleaned) }
    }

    fun detectDirectCommand(
        userText: String,
        existingFacts: List<MemoryFact>
    ): MemoryCommandIntent? {
        val trimmed = userText.trim()
        val lower = trimmed.lowercase()

        for (prefix in rememberPrefixes) {
            if (lower.startsWith(prefix)) {
                val payload = trimmed.substring(prefix.length).trim().trimEnd('.')
                if (payload.length >= 3 && !containsSensitiveSecret(payload)) {
                    return MemoryCommandIntent.RememberProposal(
                        PendingMemoryProposal(
                            id = UUID.randomUUID().toString(),
                            category = guessCategory(payload),
                            content = payload.take(400),
                            source = "command"
                        )
                    )
                }
            }
        }

        for (prefix in forgetPrefixes) {
            if (lower.startsWith(prefix)) {
                val query = trimmed.substring(prefix.length).trim().trimEnd('.')
                if (query.length >= 2) {
                    val tokens = query.lowercase().split(Regex("\\s+")).filter { it.length >= 3 }
                    val matches = existingFacts.filter { fact ->
                        val fc = fact.content.lowercase()
                        fc.contains(query.lowercase()) ||
                            (tokens.isNotEmpty() && tokens.any { t -> fc.contains(t) })
                    }
                    return MemoryCommandIntent.ForgetMatches(query, matches)
                }
            }
        }
        return null
    }

    fun guessCategory(text: String): MemoryCategory {
        val l = text.lowercase()
        return when {
            l.contains("кратк") || l.contains("подробн") || l.contains("тон") || l.contains("обращай") ->
                MemoryCategory.COMMUNICATION_PREFS
            l.contains("объясн") || l.contains("учусь") || l.contains("егэ") || l.contains("огэ") || l.contains("пример") ->
                MemoryCategory.LEARNING_PREFS
            l.contains("цель") || l.contains("хочу сдать") || l.contains("планирую поступить") || l.contains("мечта") ->
                MemoryCategory.GOALS
            l.contains("проект") || l.contains("приложен") || l.contains("стартап") || l.contains("делаю сайт") ->
                MemoryCategory.PROJECTS
            l.contains("люблю") || l.contains("увлека") || l.contains("хобби") || l.contains("интерес") ->
                MemoryCategory.INTERESTS
            l.contains("меня зовут") || l.contains("класс") || l.contains("курс") || l.contains("школ") ->
                MemoryCategory.PROFILE
            else -> MemoryCategory.USEFUL_CONTEXT
        }
    }

    fun isDuplicateFact(candidate: String, existingFacts: List<MemoryFact>): Boolean {
        val norm = normalizeForCompare(candidate)
        if (norm.length < 4) return true
        return existingFacts.any { existing ->
            val existingNorm = normalizeForCompare(existing.content)
            existingNorm == norm || existingNorm.contains(norm) || norm.contains(existingNorm)
        }
    }

    private fun normalizeForCompare(text: String): String =
        text.lowercase()
            .replace(Regex("[^a-zа-яё0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun buildSelectiveMemoryBlock(
        facts: List<MemoryFact>,
        userPrompt: String,
        studyMode: StudyMode,
        memoryEnabled: Boolean
    ): String {
        if (!memoryEnabled || facts.isEmpty()) return ""

        val promptLower = userPrompt.lowercase()
        val promptTokens = promptLower.split(Regex("\\s+")).filter { it.length >= 4 }.toSet()

        // Always prioritize communication & learning prefs + profile, plus relevant topic matches
        val scored = facts.map { fact ->
            val cat = MemoryCategory.fromRaw(fact.category)
            var score = when (cat) {
                MemoryCategory.COMMUNICATION_PREFS -> 5
                MemoryCategory.LEARNING_PREFS -> if (studyMode != StudyMode.GENERAL) 6 else 4
                MemoryCategory.PROFILE -> 4
                MemoryCategory.GOALS -> if (studyMode == StudyMode.PLANNER || studyMode == StudyMode.EXAM_PREP) 5 else 2
                MemoryCategory.PROJECTS -> 2
                MemoryCategory.INTERESTS -> 1
                MemoryCategory.USEFUL_CONTEXT -> 2
            }
            val contentLower = fact.content.lowercase()
            if (promptTokens.any { token -> contentLower.contains(token) }) {
                score += 6
            }
            fact to score
        }
            .sortedByDescending { it.second }
            .take(12)
            .map { it.first }

        if (scored.isEmpty()) return ""

        return buildString {
            appendLine("=== ДОЛГОВРЕМЕННАЯ ПАМЯТЬ NEO MEMORY (подтверждено пользователем) ===")
            scored.forEach { fact ->
                val catLabel = MemoryCategory.fromRaw(fact.category).labelRu
                appendLine("- [$catLabel] ${fact.content}")
            }
            appendLine("Учитывай эти факты естественно и только там, где они реально полезны.")
        }
    }

    fun buildMemorySummary(facts: List<MemoryFact>): String {
        if (facts.isEmpty()) {
            return "Память пока пуста. Когда в диалоге появится важный факт о ваших целях или стиле учёбы, NEO AI предложит сохранить его с вашего подтверждения."
        }
        val byCat = facts.groupBy { MemoryCategory.fromRaw(it.category) }
        return buildString {
            append("Сохранено фактов: ${facts.size}. ")
            val topCats = byCat.entries
                .sortedByDescending { it.value.size }
                .take(3)
                .joinToString(", ") { "${it.key.labelRu} (${it.value.size})" }
            append("Основные разделы: $topCats.")
        }
    }
}
