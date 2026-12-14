package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.NeoChatMessage
import com.example.ui.components.NeoBackgroundBox
import com.example.ui.components.NeoGlassCard
import com.example.ui.theme.LocalNeoColors
import com.example.viewmodel.AiChatUiState

private val QUICK_PROMPTS = listOf(
    "Спланируй мой день по приоритетам",
    "Проанализируй моё расписание и нагрузку",
    "Помоги разобрать домашнее задание",
    "Оцени прогресс по задачам и целям",
    "Как улучшить личную продуктивность?"
)

@Composable
fun NeoAiScreen(
    messages: List<NeoChatMessage>,
    chatState: AiChatUiState,
    aiDataConsent: Boolean,
    onToggleDataConsent: (Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    onClearChat: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val neo = LocalNeoColors.current
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val isBusy = chatState is AiChatUiState.Loading || chatState is AiChatUiState.Streaming

    val pulseTransition = rememberInfiniteTransition(label = "orbPulse")
    val orbScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isBusy) 1.08f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isBusy) 900 else 2400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbScale"
    )

    LaunchedEffect(messages.size, chatState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size)
        }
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
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("neo_ai_back_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Закрыть NEO AI"
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = neo.aiAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "NEO AI",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = if (aiDataConsent) "Персональный контекст включён" else "Режим без доступа к данным",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = onClearChat,
                        modifier = Modifier.testTag("neo_ai_clear_btn")
                    ) {
                        Icon(
                            Icons.Filled.DeleteSweep,
                            contentDescription = "Очистить чат",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Opt-in Data Consent Card
            NeoGlassCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                aiAccent = aiDataConsent,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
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
                            Icons.Filled.Security,
                            contentDescription = null,
                            tint = if (aiDataConsent) neo.aiAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Учитывать данные NEO LIFE",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (aiDataConsent) "Расписание, ДЗ, задачи, привычки и цели передаются в контекст" else "Ассистент видит только текст ваших сообщений",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = aiDataConsent,
                        onCheckedChange = onToggleDataConsent,
                        modifier = Modifier.testTag("neo_ai_consent_switch")
                    )
                }
            }

            // Messages or Hero Orb
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                border = BorderStroke(1.5.dp, neo.aiAccent.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .size(144.dp)
                                    .scale(orbScale)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.img_neo_ai_orb_1797241584846),
                                    contentDescription = "Сфера NEO AI",
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Чем помочь сегодня?",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Спросите про планирование дня, домашние задания, разбор расписания или цели.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(messages, key = { it.id }) { msg ->
                    ChatBubble(text = msg.text, fromUser = msg.fromUser)
                }

                when (chatState) {
                    is AiChatUiState.Loading -> {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = neo.aiAccent
                                )
                                Text(
                                    text = "NEO AI думает...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    is AiChatUiState.Streaming -> {
                        item {
                            ChatBubble(text = chatState.partialText, fromUser = false)
                        }
                    }
                    is AiChatUiState.Error -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(neo.dangerContainer)
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = chatState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = neo.danger
                                )
                            }
                        }
                    }
                    AiChatUiState.Idle -> Unit
                }
            }

            // Quick prompts
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(QUICK_PROMPTS) { prompt ->
                    Surface(
                        onClick = { if (!isBusy) onSendMessage(prompt) },
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, neo.glassBorder)
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            // Input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(1500) },
                    placeholder = { Text("Спросите NEO AI...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neo_ai_input")
                )
                Surface(
                    onClick = {
                        if (input.isNotBlank() && !isBusy) {
                            val toSend = input
                            input = ""
                            onSendMessage(toSend)
                        }
                    },
                    shape = CircleShape,
                    color = if (input.isNotBlank() && !isBusy) neo.aiAccent else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("neo_ai_send_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Отправить",
                            tint = if (input.isNotBlank() && !isBusy) androidx.compose.ui.graphics.Color(0xFF0A1D06) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(text: String, fromUser: Boolean) {
    val neo = LocalNeoColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (fromUser) 20.dp else 6.dp,
                bottomEnd = if (fromUser) 6.dp else 20.dp
            ),
            color = if (fromUser) MaterialTheme.colorScheme.primaryContainer else neo.glassSurface,
            border = BorderStroke(
                1.dp,
                if (fromUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else neo.glassBorder
            ),
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}
