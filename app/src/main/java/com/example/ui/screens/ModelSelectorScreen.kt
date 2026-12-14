package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.AiModelCategory
import com.example.ai.AiModelInfo
import com.example.ai.GeminiModelCatalog
import com.example.data.UserProfile
import com.example.ui.components.NeoBackgroundBox
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoStatusPill
import com.example.ui.theme.LocalNeoColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelSelectorScreen(
    profile: UserProfile,
    onSaveSettings: (
        autoRouting: Boolean,
        manualModelId: String,
        defaultModelId: String,
        complexModelId: String,
        homeworkModelId: String,
        visionModelId: String
    ) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val neo = LocalNeoColors.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(AiModelCategory.ALL) }

    var autoRouting by remember(profile.autoModelRouting) { mutableStateOf(profile.autoModelRouting) }
    var manualModelId by remember(profile.manualModelId) { mutableStateOf(profile.manualModelId) }
    var defaultModelId by remember(profile.defaultModelId) { mutableStateOf(profile.defaultModelId) }
    var complexModelId by remember(profile.complexModelId) { mutableStateOf(profile.complexModelId) }
    var homeworkModelId by remember(profile.homeworkModelId) { mutableStateOf(profile.homeworkModelId) }
    var visionModelId by remember(profile.visionModelId) { mutableStateOf(profile.visionModelId) }

    fun persist() {
        onSaveSettings(
            autoRouting,
            manualModelId,
            defaultModelId,
            complexModelId,
            homeworkModelId,
            visionModelId
        )
    }

    val filteredModels = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        GeminiModelCatalog.models.filter { model ->
            val catOk = selectedCategory == AiModelCategory.ALL || selectedCategory in model.categories
            val qOk = q.isEmpty() ||
                model.displayName.lowercase().contains(q) ||
                model.id.lowercase().contains(q) ||
                model.descriptionRu.lowercase().contains(q)
            catOk && qOk
        }
    }

    NeoBackgroundBox(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("model_selector_back")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Модели NEO AI", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Google Gemini • Firebase AI Logic (без API-ключей)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Auto Model Router toggle card
                item(key = "auto_router_card", contentType = "router_toggle") {
                    NeoGlassCard(aiAccent = autoRouting) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = neo.aiAccent
                                )
                                Column {
                                    Text("Автовыбор модели (Auto Router)", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = if (autoRouting) {
                                            "NEO AI сам подбирает оптимальную модель Gemini под фото, ДЗ, сложные задачи или быстрые вопросы."
                                        } else {
                                            "Ручной режим: всегда используется строго выбранная вами модель без скрытых подмен."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = autoRouting,
                                onCheckedChange = {
                                    autoRouting = it
                                    persist()
                                },
                                modifier = Modifier.testTag("auto_router_switch")
                            )
                        }
                    }
                }

                // Search & Category filters
                item(key = "search_filters", contentType = "filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it.take(60) },
                            placeholder = { Text("Поиск модели Gemini...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("model_search_input")
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AiModelCategory.entries, key = { it.name }) { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat.labelRu) }
                                )
                            }
                        }
                    }
                }

                // Catalog list
                items(
                    items = filteredModels,
                    key = { it.id },
                    contentType = { "model_card" }
                ) { model ->
                    val isSelectedManual = !autoRouting && manualModelId == model.id
                    ModelCatalogCard(
                        model = model,
                        isSelected = isSelectedManual,
                        onSelectManual = {
                            autoRouting = false
                            manualModelId = model.id
                            persist()
                        }
                    )
                }

                // Per-task defaults when Auto Router is enabled
                item(key = "task_defaults", contentType = "task_defaults") {
                    NeoGlassCard {
                        Text(
                            text = "Модели по умолчанию для сценариев",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Используются автороутером для разных типов задач.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        TaskModelRow(
                            label = "Обычный диалог",
                            selectedId = defaultModelId,
                            onPick = {
                                defaultModelId = it
                                persist()
                            }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        TaskModelRow(
                            label = "Сложные задачи (STEM / Контрольные)",
                            selectedId = complexModelId,
                            onPick = {
                                complexModelId = it
                                persist()
                            }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        TaskModelRow(
                            label = "Домашние задания (Homework Agent)",
                            selectedId = homeworkModelId,
                            onPick = {
                                homeworkModelId = it
                                persist()
                            }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        TaskModelRow(
                            label = "Анализ фото и PDF-документов",
                            selectedId = visionModelId,
                            onPick = {
                                visionModelId = it
                                persist()
                            }
                        )
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCatalogCard(
    model: AiModelInfo,
    isSelected: Boolean,
    onSelectManual: () -> Unit
) {
    val neo = LocalNeoColors.current
    NeoGlassCard(
        accentBorder = isSelected,
        aiAccent = model.isRecommendedDefault && !isSelected,
        onClick = onSelectManual,
        modifier = Modifier.testTag("model_card_${model.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(model.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${model.id} • ${model.statusLabelRu}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isSelected) {
                NeoStatusPill(
                    text = "Выбрана",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            } else if (model.isRecommendedDefault) {
                NeoStatusPill(
                    text = "Рекомендуется",
                    containerColor = neo.aiContainer,
                    contentColor = neo.aiAccent
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = model.descriptionRu,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NeoStatusPill(
                text = model.speedLabelRu,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            NeoStatusPill(
                text = "Контекст ${model.contextLabelRu}",
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            if (model.supportsVision) {
                NeoStatusPill(
                    text = "Фото / Vision",
                    containerColor = neo.infoContainer,
                    contentColor = neo.info
                )
            }
            if (model.supportsDocuments) {
                NeoStatusPill(
                    text = "PDF / Файлы",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            }
            if (model.requiresBlazeBilling) {
                NeoStatusPill(
                    text = "Требуется тариф Blaze",
                    containerColor = neo.warningContainer,
                    contentColor = neo.warning
                )
            }
        }
        if (model.requiresBlazeBilling) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = neo.warning,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "На бесплатном тарифе Spark эта модель может быть недоступна — NEO AI предложит переключиться на Hydrogen.",
                    style = MaterialTheme.typography.labelSmall,
                    color = neo.warning
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskModelRow(
    label: String,
    selectedId: String,
    onPick: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GeminiModelCatalog.models.forEach { m ->
                FilterChip(
                    selected = selectedId == m.id,
                    onClick = { onPick(m.id) },
                    label = { Text(m.shortBadge) }
                )
            }
        }
    }
}
