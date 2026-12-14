package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.NoteColorTag
import com.example.data.NoteItem
import com.example.data.encodeCheckLine
import com.example.data.parseCheckLine
import com.example.ui.components.NeoEmptyState
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoStatusPill
import com.example.ui.theme.LocalNeoColors
import com.example.ui.theme.NeoAmber
import com.example.ui.theme.NeoCoral
import com.example.ui.theme.NeoCyan
import com.example.ui.theme.NeoEmerald
import com.example.ui.theme.NeoEmeraldMuted

@Composable
private fun colorForTag(tag: NoteColorTag): Color = when (tag) {
    NoteColorTag.EMERALD -> NeoEmerald
    NoteColorTag.MINT -> NeoEmeraldMuted
    NoteColorTag.AMBER -> NeoAmber
    NoteColorTag.CORAL -> NeoCoral
    NoteColorTag.CYAN -> NeoCyan
    NoteColorTag.SLATE -> Color(0xFF8D99A3)
}

@Composable
fun NotesTabContent(
    notes: List<NoteItem>,
    onCreateNew: () -> Unit,
    onEditNote: (NoteItem) -> Unit,
    onTogglePin: (NoteItem) -> Unit,
    onToggleChecklistLine: (NoteItem, Int) -> Unit,
    onDeleteNote: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }

    val filtered = remember(notes, search) {
        notes.filter { n ->
            search.isBlank() ||
                n.title.contains(search, ignoreCase = true) ||
                n.content.contains(search, ignoreCase = true) ||
                n.category.contains(search, ignoreCase = true)
        }.sortedByDescending { it.pinned }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Поиск заметок и тегов...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("notes_search_input")
            )
        }

        if (filtered.isEmpty()) {
            item {
                NeoEmptyState(
                    icon = Icons.Filled.Description,
                    title = if (notes.isEmpty()) "Заметок пока нет" else "Заметки не найдены",
                    description = "Сохраняйте конспекты, идеи и чек-листы с цветовыми метками и закреплением.",
                    actionLabel = "Создать заметку",
                    onAction = onCreateNew,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    actionTestTag = "notes_add_empty"
                )
            }
        } else {
            items(filtered, key = { it.id }) { note ->
                val accentColor = colorForTag(NoteColorTag.fromRaw(note.colorTag))
                NeoGlassCard(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    accentBorder = note.pinned,
                    onClick = { onEditNote(note) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(accentColor)
                            )
                            Text(
                                text = note.title.ifBlank { "Без заголовка" },
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Row {
                            IconButton(onClick = { onTogglePin(note) }) {
                                Icon(
                                    Icons.Filled.PushPin,
                                    contentDescription = "Закрепить заметку",
                                    tint = if (note.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(onClick = { onDeleteNote(note.id) }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Удалить заметку",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    if (note.category.isNotBlank()) {
                        NeoStatusPill(
                            text = note.category,
                            containerColor = accentColor.copy(alpha = 0.16f),
                            contentColor = accentColor
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    if (note.content.isNotBlank()) {
                        Text(
                            text = note.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (note.checklistLines.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            note.checklistLines.forEachIndexed { idx, raw ->
                                val parsed = parseCheckLine(raw)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onToggleChecklistLine(note, idx) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (parsed.checked) accentColor else MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (parsed.checked) {
                                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                    Text(
                                        text = parsed.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textDecoration = if (parsed.checked) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditorSheet(
    initial: NoteItem,
    onDismiss: () -> Unit,
    onSave: (NoteItem) -> Unit
) {
    val neo = LocalNeoColors.current
    var title by remember { mutableStateOf(initial.title) }
    var content by remember { mutableStateOf(initial.content) }
    var category by remember { mutableStateOf(initial.category.ifBlank { "Личное" }) }
    var colorTag by remember { mutableStateOf(NoteColorTag.fromRaw(initial.colorTag)) }
    val checklist = remember { mutableStateListOf<String>().apply { addAll(initial.checklistLines) } }
    var newCheckText by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial.id.isBlank()) "Новая заметка" else "Редактировать заметку",
                style = MaterialTheme.typography.headlineMedium
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(160) },
                label = { Text("Заголовок") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = content,
                onValueChange = { content = it.take(5000) },
                label = { Text("Текст заметки") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = category,
                onValueChange = { category = it.take(60) },
                label = { Text("Категория") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Text("Цветовая метка", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NoteColorTag.entries.forEach { tag ->
                    FilterChip(
                        selected = colorTag == tag,
                        onClick = { colorTag = tag },
                        label = { Text(tag.labelRu) }
                    )
                }
            }
            Text("Чек-лист внутри заметки", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newCheckText,
                    onValueChange = { newCheckText = it.take(120) },
                    label = { Text("Пункт списка") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = {
                        if (newCheckText.isNotBlank()) {
                            checklist.add(encodeCheckLine(false, newCheckText))
                            newCheckText = ""
                        }
                    },
                    modifier = Modifier.height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Добавить пункт")
                }
            }
            checklist.forEachIndexed { idx, raw ->
                val parsed = parseCheckLine(raw)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("• ${parsed.text}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    IconButton(onClick = { checklist.removeAt(idx) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Удалить пункт", tint = neo.danger)
                    }
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            title = title,
                            content = content,
                            category = category,
                            colorTag = colorTag.name,
                            checklistLines = checklist.toList()
                        )
                    )
                },
                enabled = title.isNotBlank() || content.isNotBlank() || checklist.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_note_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Сохранить заметку")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
