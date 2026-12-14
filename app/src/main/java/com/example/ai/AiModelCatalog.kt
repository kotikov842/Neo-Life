package com.example.ai

import androidx.compose.runtime.Immutable
import com.example.data.StudyMode
import com.example.data.UserProfile

enum class AiModelCategory(val labelRu: String) {
    ALL("Все"),
    POWERFUL("Мощные"),
    BALANCED("Сбалансированные"),
    FAST("Быстрые"),
    LIGHTWEIGHT("Лёгкие"),
    VISION("Фото / Vision")
}

@Immutable
data class AiModelInfo(
    val id: String,
    val displayName: String,
    val providerName: String,
    val shortBadge: String,
    val descriptionRu: String,
    val categories: List<AiModelCategory>,
    val supportsVision: Boolean,
    val supportsDocuments: Boolean,
    val speedLabelRu: String,
    val contextLabelRu: String,
    val statusLabelRu: String,
    val requiresBlazeBilling: Boolean,
    val isRecommendedDefault: Boolean = false
)

@Immutable
data class ModelRoutingDecision(
    val model: AiModelInfo,
    val reasonRu: String,
    val isManualSelection: Boolean
)

/**
 * Clean provider abstraction so future AI providers can be added without modifying NEO AI UI.
 */
interface NeoAiProvider {
    val providerId: String
    val providerDisplayName: String
    fun supportedModels(): List<AiModelInfo>
}

object GeminiModelCatalog {
    const val MODEL_HYDROGEN = "gemini-4-hydrogen"
    const val MODEL_FLASH_38 = "gemini-3.8-flash"
    const val MODEL_FLASH_LITE = "gemini-3.5-flash-lite"
    const val MODEL_ARGON = "gemini-4-argon"

    val models: List<AiModelInfo> = listOf(
        AiModelInfo(
            id = MODEL_HYDROGEN,
            displayName = "Gemini 4 Hydrogen",
            providerName = "Google Gemini (Firebase AI Logic)",
            shortBadge = "Hydrogen",
            descriptionRu = "Флагманская универсальная модель: оптимальный баланс качества, скорости, работы с фото, PDF и учебными задачами.",
            categories = listOf(AiModelCategory.BALANCED, AiModelCategory.FAST, AiModelCategory.VISION),
            supportsVision = true,
            supportsDocuments = true,
            speedLabelRu = "Быстрая",
            contextLabelRu = "1M токенов",
            statusLabelRu = "Стабильная",
            requiresBlazeBilling = false,
            isRecommendedDefault = true
        ),
        AiModelInfo(
            id = MODEL_FLASH_38,
            displayName = "Gemini 3.8 Flash",
            providerName = "Google Gemini (Firebase AI Logic)",
            shortBadge = "3.8 Flash",
            descriptionRu = "Сбалансированная мультимодальная модель для развёрнутых объяснений, конспектов и анализа документов.",
            categories = listOf(AiModelCategory.BALANCED, AiModelCategory.FAST, AiModelCategory.VISION),
            supportsVision = true,
            supportsDocuments = true,
            speedLabelRu = "Быстрая",
            contextLabelRu = "1M токенов",
            statusLabelRu = "Стабильная",
            requiresBlazeBilling = false
        ),
        AiModelInfo(
            id = MODEL_FLASH_LITE,
            displayName = "Gemini 3.5 Flash-Lite",
            providerName = "Google Gemini (Firebase AI Logic)",
            shortBadge = "Flash-Lite",
            descriptionRu = "Сверхбыстрая лёгкая модель для коротких вопросов, мгновенных подсказок и экономичного диалога.",
            categories = listOf(AiModelCategory.LIGHTWEIGHT, AiModelCategory.FAST, AiModelCategory.VISION),
            supportsVision = true,
            supportsDocuments = true,
            speedLabelRu = "Молниеносная",
            contextLabelRu = "1M токенов",
            statusLabelRu = "Стабильная",
            requiresBlazeBilling = false
        ),
        AiModelInfo(
            id = MODEL_ARGON,
            displayName = "Gemini 4 Argon",
            providerName = "Google Gemini (Firebase AI Logic)",
            shortBadge = "Argon Pro",
            descriptionRu = "Максимальная точность для сложной математики, физики, олимпиадных задач и глубокого кода. Требуется тариф Firebase Blaze.",
            categories = listOf(AiModelCategory.POWERFUL, AiModelCategory.VISION),
            supportsVision = true,
            supportsDocuments = true,
            speedLabelRu = "Глубокое мышление",
            contextLabelRu = "1M токенов",
            statusLabelRu = "Стабильная",
            requiresBlazeBilling = true
        )
    )

    fun findById(id: String?): AiModelInfo =
        models.firstOrNull { it.id == id } ?: models.first()

    fun safeFreeFallback(): AiModelInfo = findById(MODEL_HYDROGEN)
}

object AutoModelRouter {
    private val complexKeywords = listOf(
        "докаж", "интеграл", "производн", "уравнен", "матриц", "логарифм",
        "тригонометр", "олимпиад", "алгоритм", "рефактор", "ошибк в коде",
        "код на", "python", "kotlin", "c++", "физик", "химическ", "реакц",
        "контрольн", "егэ", "огэ", "пошагов"
    )

    fun resolveModel(
        profile: UserProfile,
        userPrompt: String,
        studyMode: StudyMode,
        hasImages: Boolean,
        hasDocuments: Boolean,
        isHomeworkAgent: Boolean
    ): ModelRoutingDecision {
        if (!profile.autoModelRouting) {
            val manual = GeminiModelCatalog.findById(profile.manualModelId)
            return ModelRoutingDecision(
                model = manual,
                reasonRu = "Выбрано вручную",
                isManualSelection = true
            )
        }

        val normalized = userPrompt.trim().lowercase()

        if (hasImages || hasDocuments) {
            val visionModel = GeminiModelCatalog.findById(profile.visionModelId)
            return ModelRoutingDecision(
                model = visionModel,
                reasonRu = if (hasImages) "Автовыбор: анализ фото" else "Автовыбор: разбор документа",
                isManualSelection = false
            )
        }

        if (isHomeworkAgent || studyMode == StudyMode.HOMEWORK) {
            val hwModel = GeminiModelCatalog.findById(profile.homeworkModelId)
            return ModelRoutingDecision(
                model = hwModel,
                reasonRu = "Автовыбор: домашнее задание",
                isManualSelection = false
            )
        }

        val isComplexRequest = studyMode == StudyMode.SOLVER ||
            studyMode == StudyMode.EXAM_PREP ||
            normalized.length >= 260 ||
            complexKeywords.any { it in normalized }

        if (isComplexRequest) {
            val complexModel = GeminiModelCatalog.findById(profile.complexModelId)
            return ModelRoutingDecision(
                model = complexModel,
                reasonRu = "Автовыбор: сложная учебная задача",
                isManualSelection = false
            )
        }

        val isQuickCasual = studyMode == StudyMode.GENERAL &&
            normalized.length in 1..64 &&
            !normalized.contains("\n")

        if (isQuickCasual) {
            return ModelRoutingDecision(
                model = GeminiModelCatalog.findById(GeminiModelCatalog.MODEL_FLASH_LITE),
                reasonRu = "Автовыбор: быстрый ответ",
                isManualSelection = false
            )
        }

        val defaultModel = GeminiModelCatalog.findById(profile.defaultModelId)
        return ModelRoutingDecision(
            model = defaultModel,
            reasonRu = "Автовыбор: универсальный режим",
            isManualSelection = false
        )
    }
}
