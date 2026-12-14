package com.example.school

import androidx.compose.runtime.Immutable

enum class SchoolPortalType(val title: String, val subtitle: String, val regionLabel: String) {
    MOYA_SHKOLA_DIARY_MO(
        title = "Моя школа. Дневник",
        subtitle = "Московская область (Школьный портал МО)",
        regionLabel = "Московская область"
    ),
    MOYA_SHKOLA_FEDERAL(
        title = "ФГИС «Моя школа»",
        subtitle = "Единый федеральный портал образования",
        regionLabel = "РФ"
    )
}

@Immutable
data class PortalCapabilityReport(
    val portal: SchoolPortalType,
    val directApiAvailable: Boolean,
    val statusBadgeRu: String,
    val honestExplanationRu: String,
    val supportedImportMethodsRu: List<String>
)

interface SchoolPortalConnector {
    fun getReport(portal: SchoolPortalType): PortalCapabilityReport
}

/**
 * Honest, Google Play compliant connector architecture for "Моя школа. Дневник".
 * Never requests Госуслуги credentials, never scrapes private web sessions, and never uses NotificationListenerService.
 */
class HonestSchoolPortalConnector : SchoolPortalConnector {
    override fun getReport(portal: SchoolPortalType): PortalCapabilityReport = when (portal) {
        SchoolPortalType.MOYA_SHKOLA_DIARY_MO -> PortalCapabilityReport(
            portal = portal,
            directApiAvailable = false,
            statusBadgeRu = "Официальный API закрыт",
            honestExplanationRu = "«Моя школа. Дневник» (Московская область) использует авторизацию через ЕСИА (Госуслуги) и не предоставляет открытый публичный API для сторонних приложений. NEO LIFE не обходит защиту Госуслуг и не запрашивает ваш пароль.",
            supportedImportMethodsRu = listOf(
                "Распознавание скриншотов дневника через NEO AI Vision (1–3 фото → предпросмотр → сохранение)",
                "Импорт файлов расписания и ДЗ в форматах JSON, CSV и ICS",
                "Полная облачная синхронизация и офлайн-кэш внутри NEO LIFE"
            )
        )

        SchoolPortalType.MOYA_SHKOLA_FEDERAL -> PortalCapabilityReport(
            portal = portal,
            directApiAvailable = false,
            statusBadgeRu = "Требуется OAuth-партнёрство",
            honestExplanationRu = "Прямой доступ к ФГИС «Моя школа» возможен только при официальном партнёрском подключении к ЕСИА. Архитектура NEO LIFE готова к подключению официального коннектора при появлении публичного API.",
            supportedImportMethodsRu = listOf(
                "Импорт расписания и домашних заданий через скриншоты или файлы JSON/CSV/ICS",
                "Живые таймеры уроков, перемен и контрольных работ"
            )
        )
    }
}
