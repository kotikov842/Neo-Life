package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.AiDocumentAttachment
import com.example.ai.AiImageAttachment
import com.example.ai.GeminiModelCatalog
import com.example.ai.MemoryCommandIntent
import com.example.data.AiConversation
import com.example.data.AiStoredMessage
import com.example.data.HomeworkAgentMode
import com.example.data.HomeworkItem
import com.example.data.MemoryCategory
import com.example.data.MemoryFact
import com.example.data.NeoDateUtils
import com.example.data.PendingMemoryProposal
import com.example.data.StudyMode
import com.example.data.UserProfile
import com.example.ui.components.NeoBackgroundBox
import com.example.ui.components.NeoGlassCard
import com.example.ui.components.NeoStatusPill
import com.example.ui.theme.LocalNeoColors
import com.example.viewmodel.AiChatUiState

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NeoAiScreen(
    profile: UserProfile,
    conversations: List<AiConversation>,
    activeConversationId: String?,
    messages: List<AiStoredMessage>,
    chatState: AiChatUiState,
    studyMode: StudyMode,
    linkedHomework: HomeworkItem?,
    homeworkMode: HomeworkAgentMode,
    attachedImages: List<AiImageAttachment>,
    attachedDocuments: List<AiDocumentAttachment>,
    pendingMemoryProposals: List<PendingMemoryProposal>,
    pendingForgetIntent: MemoryCommandIntent.ForgetMatches?,
    onSelectStudyMode: (StudyMode) -> Unit,
    onSelectHomeworkMode: (HomeworkAgentMode) -> Unit,
    onMarkHomeworkDone: (HomeworkItem) -> Unit,
    onToggleDataConsent: (Boolean) -> Unit,
    onAttachImages: (List<Uri>) -> Unit,
    onAttachDocument: (Uri) -> Unit,
    onRemoveImage: (String) -> Unit,
    onRemoveDocument: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onRegenerateLast: () -> Unit,
    onSwitchFallbackModel: (String) -> Unit,
    onSaveAnswerToNotes: (title: String, content: String) -> Unit,
    onSelectConversation: (AiConversation) -> Unit,
    onNewConversation: () -> Unit,
    onDeleteConversation: (String) -> Unit,
    onApproveMemoryProposal: (PendingMemoryProposal, String, MemoryCategory) -> Unit,
    onDismissMemoryProposal: (String) -> Unit,
    onConfirmForgetMemories: (List<MemoryFact>) -> Unit,
    onDismissForgetIntent: () -> Unit,
    onOpenModelSelector: () -> Unit,
    onOpenMemoryScreen: () -> Unit,
    onShowToast: (String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val neo = LocalNeoColors.current
    val listState = rememberLazyListState()

    var input by remember { mutableStateOf("") }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showCompleteHwDialog by remember { mutableStateOf(false) }

    val isGenerating = chatState is AiChatUiState.Loading || chatState is AiChatUiState.Streaming

    val activeModelLabel = remember(profile.autoModelRouting, profile.manualModelId) {
        if (profile.autoModelRouting) "Auto • Gemini"
        else GeminiModelCatalog.findById(profile.manualModelId).shortBadge
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4),
        onResult = { uris ->
            if (uris.isNotEmpty()) onAttachImages(uris)
        }
    )

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) onAttachDocument(uri)
        }
    )

    // Scroll only when a new message is added or streaming starts (never on every token to preserve 120 Hz!)
    LaunchedEffect(messages.size, chatState is AiChatUiState.Loading) {
        val total = messages.size + (if (chatState != AiChatUiState.Idle) 1 else 0)
        if (total > 0) {
            listState.scrollToItem(total - 1)
        }
    }

    val sendButtonBrush = remember(neo.aiAccent, neo.aiAccentSecondary) {
        Brush.horizontalGradient(listOf(neo.aiAccent, neo.aiAccentSecondary))
    }

    NeoBackgroundBox(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("ai_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Закрыть NEO AI")
                }

                // Model selector pill
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(neo.aiContainer)
                        .border(1.dp, neo.aiAccent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenModelSelector)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("ai_model_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = neo.aiAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NEO AI 3.0",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = activeModelLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = neo.aiAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.Filled.Tune,
                        contentDescription = "Выбрать модель",
                        tint = neo.aiAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // NEO Memory icon with badge
                Box {
                    IconButton(
                        onClick = onOpenMemoryScreen,
                        modifier = Modifier.testTag("ai_memory_btn")
                    ) {
                        Icon(
                            Icons.Filled.Psychology,
                            contentDescription = "NEO Memory",
                            tint = if (profile.memoryEnabled) neo.aiAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (pendingMemoryProposals.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(neo.warning),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = pendingMemoryProposals.size.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Black
                            )
                        }
                    }
                }

                // History sheet button
                IconButton(
                    onClick = { showHistorySheet = true },
                    modifier = Modifier.testTag("ai_history_btn")
                ) {
                    Icon(Icons.Filled.Forum, contentDescription = "История диалогов")
                }

                // New chat
                IconButton(
                    onClick = onNewConversation,
                    modifier = Modifier.testTag("ai_new_chat_btn")
                ) {
                    Icon(Icons.Filled.AddComment, contentDescription = "Новый диалог")
                }
            }

            // 5 Smart Study Modes strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                items(StudyMode.entries, key = { it.name }) { mode ->
                    FilterChip(
                        selected = studyMode == mode,
                        onClick = { onSelectStudyMode(mode) },
                        label = { Text(mode.shortLabelRu) },
                        modifier = Modifier.testTag("study_mode_${mode.name}")
                    )
                }
            }

            // Linked Homework Agent banner
            if (linkedHomework != null) {
                NeoGlassCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    aiAccent = true,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Homework Agent • ${linkedHomework.subject}",
                                style = MaterialTheme.typography.labelMedium,
                                color = neo.aiAccent
                            )
                            Text(
                                text = linkedHomework.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!linkedHomework.completed) {
                            OutlinedButton(
                                onClick = { showCompleteHwDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("hw_agent_mark_done_btn")
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Выполнено", style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            NeoStatusPill(
                                text = "Сдано",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(HomeworkAgentMode.entries, key = { it.name }) { hMode ->
                            FilterChip(
                                selected = homeworkMode == hMode,
                                onClick = { onSelectHomeworkMode(hMode) },
                                label = { Text(hMode.labelRu) },
                                modifier = Modifier.testTag("hw_mode_${hMode.name}")
                            )
                        }
                    }
                }
            } else {
                // Compact data consent row when not in Homework Agent
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (profile.aiDataConsent) "Доступ к расписанию, ДЗ и контрольным: вкл"
                        else "Доступ NEO AI к вашим данным выключен",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (profile.aiDataConsent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = profile.aiDataConsent,
                        onCheckedChange = onToggleDataConsent,
                        modifier = Modifier.testTag("ai_consent_switch")
                    )
                }
            }

            // Messages or Empty state
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messages.isEmpty() && chatState == AiChatUiState.Idle) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item(key = "ai_empty_hero") {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_neo_ai_orb_1797241584846),
                                    contentDescription = "Сфера NEO AI",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(104.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, neo.aiAccent.copy(alpha = 0.5f), CircleShape)
                                )
                                Text(
                                    text = if (linkedHomework != null) "Разберём ДЗ по «${linkedHomework.subject}»"
                                    else "NEO AI • ${studyMode.labelRu}",
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Text(
                                    text = linkedHomework?.let { homeworkMode.descriptionRu } ?: studyMode.descriptionRu,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        item(key = "ai_quick_prompts") {
                            val suggestions = remember(studyMode, linkedHomework) {
                                when {
                                    linkedHomework != null -> listOf(
                                        "Помоги с заданием «${linkedHomework.title}» в режиме «${homeworkMode.labelRu}»",
                                        "Объясни теорию, которая нужна для этого задания",
                                        "Дай план решения по шагам и проверь типичные ошибки"
                                    )
                                    studyMode == StudyMode.TEACHER -> listOf(
                                        "Объясни простыми словами законы Ньютона с примерами",
                                        "Помоги разобраться с производной и проверь меня вопросом"
                                    )
                                    studyMode == StudyMode.SOLVER -> listOf(
                                        "Реши пошагово квадратное уравнение 2x² - 5x + 2 = 0",
                                        "Разбери задачу на движение с проверкой размерностей"
                                    )
                                    studyMode == StudyMode.EXAM_PREP -> listOf(
                                        "Составь план подготовки к ближайшей контрольной",
                                        "Сделай короткий тест из 5 вопросов для тренировки"
                                    )
                                    studyMode == StudyMode.PLANNER -> listOf(
                                        "Составь план на сегодня по моему расписанию и ДЗ",
                                        "Какие задачи и ДЗ самые срочные на этой неделе?"
                                    )
                                    else -> listOf(
                                        "Какие у меня уроки и ДЗ на сегодня?",
                                        "Спланируй моё время на вечер после школы",
                                        "Помоги разобрать сложную тему по шагам"
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                suggestions.forEach { prompt ->
                                    NeoGlassCard(
                                        aiAccent = true,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                        onClick = { onSendMessage(prompt) }
                                    ) {
                                        Text(prompt, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(
                            items = messages,
                            key = { idx, m -> m.id.ifBlank { "msg_${idx}_${m.clientTimestampMillis}" } },
                            contentType = { _, m -> m.role }
                        ) { idx, msg ->
                            val isLastAssistant = msg.role == "assistant" && idx == messages.lastIndex && !isGenerating
                            ChatBubbleItem(
                                message = msg,
                                showRegenerate = isLastAssistant,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(msg.text))
                                    onShowToast("Ответ скопирован")
                                },
                                onSaveToNotes = {
                                    val title = linkedHomework?.let { "Решение ДЗ: ${it.subject} — ${it.title}" }
                                        ?: "NEO AI: ${msg.text.lineSequence().firstOrNull().orEmpty().take(50)}"
                                    onSaveAnswerToNotes(title, msg.text)
                                },
                                onRegenerate = onRegenerateLast
                            )
                        }

                        when (chatState) {
                            is AiChatUiState.Loading -> {
                                item(key = "ai_loading", contentType = "loading") {
                                    NeoGlassCard(aiAccent = true, contentPadding = PaddingValues(14.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = neo.aiAccent
                                            )
                                            Column {
                                                Text(
                                                    text = "${chatState.modelName} думает...",
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                                Text(
                                                    text = chatState.routingReason,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            is AiChatUiState.Streaming -> {
                                item(key = "ai_streaming", contentType = "streaming") {
                                    NeoGlassCard(aiAccent = true, contentPadding = PaddingValues(14.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            NeoStatusPill(
                                                text = chatState.modelName,
                                                containerColor = neo.aiContainer,
                                                contentColor = neo.aiAccent
                                            )
                                            Text(
                                                text = chatState.routingReason,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = chatState.partialText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            is AiChatUiState.ModelUnavailable -> {
                                item(key = "ai_unavailable", contentType = "error") {
                                    NeoGlassCard(contentPadding = PaddingValues(14.dp)) {
                                        Text(
                                            text = "Модель недоступна",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = neo.warning
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = chatState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = { onSwitchFallbackModel(chatState.fallbackModelId) },
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Переключиться на ${GeminiModelCatalog.findById(chatState.fallbackModelId).displayName}")
                                        }
                                    }
                                }
                            }

                            is AiChatUiState.Error -> {
                                item(key = "ai_error", contentType = "error") {
                                    NeoGlassCard(contentPadding = PaddingValues(14.dp)) {
                                        Text(
                                            text = "Ошибка NEO AI: ${chatState.message}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = neo.danger
                                        )
                                    }
                                }
                            }

                            AiChatUiState.Idle -> Unit
                        }
                    }
                }
            }

            // Inline NEO Memory Confirmation Banner (user must confirm before saving!)
            val topProposal = pendingMemoryProposals.firstOrNull()
            if (topProposal != null) {
                NeoGlassCard(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    aiAccent = true,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Запомнить в NEO Memory? (${topProposal.category.labelRu})",
                            style = MaterialTheme.typography.labelMedium,
                            color = neo.aiAccent
                        )
                        IconButton(
                            onClick = { onDismissMemoryProposal(topProposal.id) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Отклонить", modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        text = topProposal.content,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApproveMemoryProposal(topProposal, topProposal.content, topProposal.category) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("inline_memory_approve_btn")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Сохранить", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onOpenMemoryScreen,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Изменить", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            } else if (pendingForgetIntent != null) {
                NeoGlassCard(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Text(
                        text = "Удалить из NEO Memory (${pendingForgetIntent.matchingFacts.size})?",
                        style = MaterialTheme.typography.labelMedium,
                        color = neo.warning
                    )
                    Text(
                        text = pendingForgetIntent.matchingFacts.joinToString("; ") { it.content }.take(160),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onConfirmForgetMemories(pendingForgetIntent.matchingFacts) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Удалить")
                        }
                        OutlinedButton(
                            onClick = onDismissForgetIntent,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Отмена")
                        }
                    }
                }
            }

            // Attachment preview bar
            if (attachedImages.isNotEmpty() || attachedDocuments.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(attachedImages, key = { it.id }) { img ->
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, neo.aiAccent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        ) {
                            Image(
                                bitmap = img.bitmap.asImageBitmap(),
                                contentDescription = img.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.7f))
                                    .clickable { onRemoveImage(img.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Убрать фото", tint = Color.White, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                    items(attachedDocuments, key = { it.id }) { doc ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text(
                                text = doc.displayName.take(22),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Убрать файл",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onRemoveDocument(doc.id) }
                            )
                        }
                    }
                }
            }

            // Input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isGenerating,
                    modifier = Modifier.testTag("ai_attach_photo_btn")
                ) {
                    Icon(
                        Icons.Filled.PhotoLibrary,
                        contentDescription = "Прикрепить фото",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = {
                        docPicker.launch(
                            arrayOf(
                                "application/pdf",
                                "text/plain",
                                "text/markdown",
                                "text/csv",
                                "application/json",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                            )
                        )
                    },
                    enabled = !isGenerating,
                    modifier = Modifier.testTag("ai_attach_doc_btn")
                ) {
                    Icon(
                        Icons.Filled.AttachFile,
                        contentDescription = "Прикрепить документ",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(3000) },
                    placeholder = {
                        Text(
                            text = if (linkedHomework != null) "Вопрос по ДЗ или прикрепите фото..."
                            else "Спросите NEO AI..."
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = neo.glassSurface,
                        unfocusedContainerColor = neo.glassSurface,
                        focusedBorderColor = neo.aiAccent,
                        unfocusedBorderColor = neo.glassBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_input_field")
                )

                if (isGenerating) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(neo.dangerContainer)
                            .clickable(onClick = onStopGeneration)
                            .testTag("ai_stop_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Stop,
                            contentDescription = "Остановить генерацию",
                            tint = neo.danger
                        )
                    }
                } else {
                    val canSend = input.isNotBlank() || attachedImages.isNotEmpty() || attachedDocuments.isNotEmpty()
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(sendButtonBrush)
                            .clickable(enabled = canSend) {
                                val text = input.trim()
                                input = ""
                                onSendMessage(text)
                            }
                            .testTag("ai_send_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Отправить",
                            tint = Color(0xFF061B0D)
                        )
                    }
                }
            }
        }
    }

    // Conversation History Sheet with search
    if (showHistorySheet) {
        var searchQuery by remember { mutableStateOf("") }
        val filteredConvs = remember(conversations, searchQuery) {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) conversations
            else conversations.filter {
                it.title.lowercase().contains(q) || it.preview.lowercase().contains(q)
            }
        }
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("История диалогов (${conversations.size})", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = {
                        showHistorySheet = false
                        onNewConversation()
                    }) {
                        Text("+ Новый чат")
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(80) },
                    placeholder = { Text("Поиск по истории...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredConvs.isEmpty()) {
                        item {
                            Text(
                                text = "Диалоги не найдены.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        items(filteredConvs, key = { it.id }) { conv ->
                            val isActive = conv.id == activeConversationId
                            NeoGlassCard(
                                accentBorder = isActive,
                                contentPadding = PaddingValues(12.dp),
                                onClick = {
                                    onSelectConversation(conv)
                                    showHistorySheet = false
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = conv.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (conv.preview.isNotBlank()) {
                                            Text(
                                                text = conv.preview,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${StudyMode.fromRaw(conv.studyMode).shortLabelRu} • ${NeoDateUtils.formatDateTimeRu(conv.lastActivityMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteConversation(conv.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Удалить диалог", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Explicit user confirmation before marking Homework as completed
    if (showCompleteHwDialog && linkedHomework != null) {
        AlertDialog(
            onDismissRequest = { showCompleteHwDialog = false },
            title = { Text("Отметить ДЗ выполненным?") },
            text = { Text("Подтвердите, что задание «${linkedHomework.title}» (${linkedHomework.subject}) готово и можно отметить его выполненным.") },
            confirmButton = {
                Button(onClick = {
                    showCompleteHwDialog = false
                    onMarkHomeworkDone(linkedHomework)
                }) {
                    Text("Подтвердить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCompleteHwDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun ChatBubbleItem(
    message: AiStoredMessage,
    showRegenerate: Boolean,
    onCopy: () -> Unit,
    onSaveToNotes: () -> Unit,
    onRegenerate: () -> Unit
) {
    val neo = LocalNeoColors.current
    val isUser = message.role == "user"
    val timeText = remember(message.clientTimestampMillis) {
        if (message.clientTimestampMillis > 0L) NeoDateUtils.formatTimeRu(message.clientTimestampMillis) else ""
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 330.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (isUser) 20.dp else 6.dp,
                        bottomEnd = if (isUser) 6.dp else 20.dp
                    )
                )
                .background(if (isUser) MaterialTheme.colorScheme.primaryContainer else neo.glassSurface)
                .border(
                    width = 1.dp,
                    color = if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else neo.aiAccent.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (isUser) 20.dp else 6.dp,
                        bottomEnd = if (isUser) 6.dp else 20.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (!isUser && message.modelId.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Text(
                        text = GeminiModelCatalog.findById(message.modelId).shortBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = neo.aiAccent
                    )
                    Text(
                        text = "• ${StudyMode.fromRaw(message.studyMode).shortLabelRu}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isUser && message.attachmentSummary.isNotBlank()) {
                Text(
                    text = "📎 ${message.attachmentSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isUser) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Копировать", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = onSaveToNotes,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = "В заметки", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        if (showRegenerate) {
                            IconButton(
                                onClick = onRegenerate,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Перегенерировать", modifier = Modifier.size(16.dp), tint = neo.aiAccent)
                            }
                        }
                    }
                }
            }
        }
    }
}
