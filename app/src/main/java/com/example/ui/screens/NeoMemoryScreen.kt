package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.NeoMemoryEngine
import com.example.data.MemoryCategory
import com.example.data.MemoryFact
import com.example.data.MemoryLogItem
import com.example.data.NeoDateUtils
import com.example.data.PendingMemoryProposal
import com.example.ui.components.NeoBackgroundBox
import com.example.ui.components.NeoEmptyState
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoStatusPill
import com.example.ui.theme.LocalNeoColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NeoMemoryScreen(
    memoryEnabled: Boolean,
    facts: List<MemoryFact>,
    logs: List<MemoryLogItem>,
    pendingProposals: List<PendingMemoryProposal>,
    onToggleEnabled: (Boolean) -> Unit,
    onApproveProposal: (PendingMemoryProposal, String, MemoryCategory) -> Unit,
    onDismissProposal: (String) -> Unit,
    onSaveFact: (MemoryFact) -> Unit,
    onDeleteFact: (MemoryFact) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val neo = LocalNeoColors.current
    var selectedCategory by remember { mutableStateOf<MemoryCategory?>(null) }
    var editingFact by remember { mutableStateOf<MemoryFact?>(null) }
    var editingProposal by remember { mutableStateOf<PendingMemoryProposal?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }

    val filteredFacts = remember(facts, selectedCategory) {
        val list = if (selectedCategory == null) facts
        else facts.filter { it.category == selectedCategory!!.name }
        list.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
    }

    val lastUpdatedText = remember(facts, logs) {
        val latestFact = facts.mapNotNull { it.updatedAt?.toDate()?.time }.maxOrNull() ?: 0L
        val latestLog = logs.maxOfOrNull { it.timestampMillis } ?: 0L
        val latest = maxOf(latestFact, latestLog)
        if (latest > 0L) NeoDateUtils.formatDateTimeRu(latest) else "Ещё не обновлялась"
    }

    val summaryText = remember(facts) { NeoMemoryEngine.buildMemorySummary(facts) }

    NeoBackgroundBox(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("memory_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("NEO Memory", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Долговременная память с вашим подтверждением",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (facts.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier.testTag("memory_clear_all_btn")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Очистить память", tint = neo.danger)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Summary & master switch
                    item(key = "memory_summary", contentType = "summary") {
                        NeoGlassCard(aiAccent = memoryEnabled) {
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
                                    Icon(Icons.Filled.Psychology, contentDescription = null, tint = neo.aiAccent)
                                    Column {
                                        Text("Использовать NEO Memory", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Обновлено: $lastUpdatedText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = memoryEnabled,
                                    onCheckedChange = onToggleEnabled,
                                    modifier = Modifier.testTag("memory_enabled_switch")
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Изолировано вашим аккаунтом Google. Пароли, ключи и секреты блокируются автоматически.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Pending confirmation queue
                    if (pendingProposals.isNotEmpty()) {
                        item(key = "pending_header", contentType = "section_header") {
                            Text(
                                text = "Ожидают подтверждения (${pendingProposals.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = neo.aiAccent
                            )
                        }
                        items(
                            items = pendingProposals,
                            key = { "pending_${it.id}" },
                            contentType = { "pending_card" }
                        ) { proposal ->
                            NeoGlassCard(aiAccent = true) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NeoStatusPill(
                                        text = proposal.category.labelRu,
                                        containerColor = neo.aiContainer,
                                        contentColor = neo.aiAccent
                                    )
                                    Text(
                                        text = if (proposal.source == "command") "Команда «Запомни»" else "Из диалога",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(proposal.content, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onApproveProposal(proposal, proposal.content, proposal.category) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Сохранить")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            editingProposal = proposal
                                            editingFact = null
                                            showEditorSheet = true
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Изменить", modifier = Modifier.size(16.dp))
                                    }
                                    OutlinedButton(
                                        onClick = { onDismissProposal(proposal.id) },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Отклонить", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Category filter bar
                    item(key = "cat_filters", contentType = "filters") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedCategory == null,
                                    onClick = { selectedCategory = null },
                                    label = { Text("Все (${facts.size})") }
                                )
                            }
                            items(MemoryCategory.entries, key = { it.name }) { cat ->
                                val count = facts.count { it.category == cat.name }
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(if (count > 0) "${cat.labelRu} ($count)" else cat.labelRu) }
                                )
                            }
                        }
                    }

                    // Facts list
                    if (filteredFacts.isEmpty()) {
                        item(key = "empty_facts", contentType = "empty") {
                            NeoEmptyState(
                                icon = Icons.Filled.Psychology,
                                title = "В этом разделе пока нет фактов",
                                description = "Напишите в чате «Запомни, что я готовлюсь к ОГЭ по физике» или добавьте факт вручную.",
                                actionLabel = "Добавить факт",
                                onAction = {
                                    editingFact = null
                                    editingProposal = null
                                    showEditorSheet = true
                                },
                                actionTestTag = "memory_add_empty_btn"
                            )
                        }
                    } else {
                        items(
                            items = filteredFacts,
                            key = { it.id },
                            contentType = { "memory_fact" }
                        ) { fact ->
                            val cat = MemoryCategory.fromRaw(fact.category)
                            NeoGlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NeoStatusPill(
                                        text = cat.labelRu,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.primary
                                    )
                                    Row {
                                        IconButton(onClick = {
                                            editingFact = fact
                                            editingProposal = null
                                            showEditorSheet = true
                                        }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Редактировать факт", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onDeleteFact(fact) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Удалить факт", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                Text(fact.content, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    // Memory Change Log toggle
                    if (logs.isNotEmpty()) {
                        item(key = "logs_toggle", contentType = "logs_header") {
                            OutlinedButton(
                                onClick = { showLogs = !showLogs },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (showLogs) "Скрыть журнал изменений" else "Журнал изменений памяти (${logs.size})")
                            }
                        }
                        if (showLogs) {
                            val sortedLogs = logs.sortedByDescending { it.timestampMillis }.take(20)
                            items(
                                items = sortedLogs,
                                key = { "log_${it.id}" },
                                contentType = { "log_row" }
                            ) { logItem ->
                                NeoGlassCard(contentPadding = PaddingValues(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = when (logItem.action) {
                                                "added" -> "Добавлено"
                                                "edited" -> "Изменено"
                                                "deleted" -> "Удалено"
                                                else -> "Очищено"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = NeoDateUtils.formatDateTimeRu(logItem.timestampMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = logItem.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = {
                    editingFact = null
                    editingProposal = null
                    showEditorSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("memory_add_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить факт в память")
            }
        }
    }

    if (showEditorSheet) {
        val initialText = editingProposal?.content ?: editingFact?.content.orEmpty()
        val initialCat = editingProposal?.category
            ?: editingFact?.let { MemoryCategory.fromRaw(it.category) }
            ?: MemoryCategory.USEFUL_CONTEXT

        var textInput by remember(initialText) { mutableStateOf(initialText) }
        var catInput by remember(initialCat) { mutableStateOf(initialCat) }

        ModalBottomSheet(onDismissRequest = { showEditorSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = when {
                        editingProposal != null -> "Подтвердить и изменить факт"
                        editingFact != null -> "Редактировать факт памяти"
                        else -> "Новый факт NEO Memory"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it.take(400) },
                    label = { Text("Что важно учитывать NEO AI?") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Категория", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MemoryCategory.entries.forEach { c ->
                        FilterChip(
                            selected = catInput == c,
                            onClick = { catInput = c },
                            label = { Text(c.labelRu) }
                        )
                    }
                }
                Button(
                    onClick = {
                        val prop = editingProposal
                        if (prop != null) {
                            onApproveProposal(prop, textInput.trim(), catInput)
                        } else {
                            onSaveFact(
                                (editingFact ?: MemoryFact(source = "manual")).copy(
                                    category = catInput.name,
                                    content = textInput.trim()
                                )
                            )
                        }
                        showEditorSheet = false
                    },
                    enabled = textInput.trim().length >= 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Сохранить в NEO Memory")
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Очистить NEO Memory?") },
            text = { Text("Все сохранённые долговременные факты (${facts.size}) будут удалены. Это действие нельзя отменить.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearAll()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = neo.dangerContainer,
                        contentColor = neo.danger
                    )
                ) {
                    Text("Очистить всё")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}
