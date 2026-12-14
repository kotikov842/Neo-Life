package com.example.school

import com.example.data.GradeItem
import com.example.data.HomeworkItem
import com.example.data.Lesson

enum class SchoolPortalType(val title: String, val subtitle: String) {
    MY_SCHOOL(
        title = "Моя школа",
        subtitle = "ФГИС «Моя школа» — единый образовательный портал"
    ),
    MY_SCHOOL_DIARY(
        title = "Моя школа. Дневник",
        subtitle = "Электронный дневник: расписание, ДЗ и оценки"
    )
}

sealed interface PortalConnectionStatus {
    data class Disconnected(val reason: String) : PortalConnectionStatus
    data object ReadyForOfficialApi : PortalConnectionStatus
}

data class PortalSyncPayload(
    val lessons: List<Lesson> = emptyList(),
    val homework: List<HomeworkItem> = emptyList(),
    val grades: List<GradeItem> = emptyList()
)

/**
 * Clean architectural adapter for future official integration with
 * "Моя школа" and "Моя школа. Дневник". Never simulates unauthorized connections.
 */
interface SchoolPortalConnector {
    fun getStatus(portal: SchoolPortalType): PortalConnectionStatus
    suspend fun fetchSyncPayload(portal: SchoolPortalType): Result<PortalSyncPayload>
}

class DisconnectedSchoolPortalConnector : SchoolPortalConnector {
    override fun getStatus(portal: SchoolPortalType): PortalConnectionStatus =
        PortalConnectionStatus.Disconnected(
            reason = "Интеграция не подключена: официальный публичный API и разрешённый OAuth-шлюз для «${portal.title}» не активированы. Вы можете вести расписание, ДЗ и оценки вручную — архитектура готова к подключению официального коннектора."
        )

    override suspend fun fetchSyncPayload(portal: SchoolPortalType): Result<PortalSyncPayload> =
        Result.failure(
            UnsupportedOperationException(
                "Сервис «${portal.title}» не подключён: требуется официальный авторизованный доступ API."
            )
        )
}
