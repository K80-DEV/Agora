package com.newoether.agora.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.newoether.agora.R
import com.newoether.agora.model.ChatMessage
import com.newoether.agora.model.MessageStatus
import com.newoether.agora.model.Participant
import com.newoether.agora.ui.chat.bottombar.rememberVoiceChatLaunchers
import com.newoether.agora.viewmodel.ChatViewModel
import com.newoether.agora.viewmodel.NEW_CHAT_WORKSPACE_ID
import com.newoether.agora.viewmodel.VoiceChatPhase
import com.newoether.agora.viewmodel.VoiceChatUiState

/**
 * The device assistant surface (upstream issue #36): a compact card floating over the
 * app that summoned it, backed by the same process-scoped conversation runtime as the
 * main screen. Voice runs through the existing full-duplex Voice Chat engine and text
 * through the composer submission path; both keep running after the card is dismissed
 * (VoiceCallService for open calls, the generation foreground lease for text).
 */
@Composable
fun AssistantCard(
    viewModel: ChatViewModel,
    onClose: () -> Unit,
) {
    val voiceChat = viewModel.voiceChat
    val voiceState by voiceChat.uiState.collectAsState()
    val voiceAvailable by voiceChat.isAvailable.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val currentConversationId by viewModel.currentConversationId.collectAsState()
    val isNewChatMode by viewModel.isNewChatMode.collectAsState()
    val submission = viewModel.conversationComposerSubmission

    // Same owner rule the chat screen uses: the new-chat workspace until a real
    // conversation exists, then that conversation's id.
    val ownerId = if (isNewChatMode) NEW_CHAT_WORKSPACE_ID
    else currentConversationId ?: NEW_CHAT_WORKSPACE_ID

    val launchers = rememberVoiceChatLaunchers(voiceChat = voiceChat, ownerId = ownerId)

    // Assistant feel (issue #36): summoning the card starts listening whenever the
    // speech stack is ready. Missing engines degrade to text-only, never block it.
    LaunchedEffect(voiceAvailable) {
        if (voiceAvailable && !voiceState.isSessionOpen) launchers.startVoiceChat()
    }

    val transcript = messages
        .filter {
            it.participant == Participant.USER ||
                it.participant == Participant.MODEL ||
                it.participant == Participant.ERROR
        }
        .takeLast(6)
    val transcriptScroll = rememberScrollState()
    LaunchedEffect(transcript.size) { transcriptScroll.scrollTo(transcriptScroll.maxValue) }

    var draft by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onClose),
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .navigationBarsPadding(),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.assistant_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(assistantStatusRes(voiceState)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.assistant_close),
                        )
                    }
                }
                if (transcript.isEmpty()) {
                    Text(
                        text = stringResource(R.string.assistant_empty_transcript),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 220.dp)
                            .verticalScroll(transcriptScroll),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        transcript.forEach { message ->
                            AssistantTranscriptLine(viewModel, message)
                        }
                    }
                }
                if (!voiceAvailable) {
                    Text(
                        text = stringResource(R.string.assistant_voice_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.assistant_text_hint)) },
                        maxLines = 3,
                    )
                    if (voiceState.isSessionOpen) {
                        IconButton(onClick = { voiceChat.toggleMute() }) {
                            Icon(
                                if (voiceState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = stringResource(
                                    if (voiceState.isMuted) R.string.assistant_unmute else R.string.assistant_mute,
                                ),
                            )
                        }
                        IconButton(onClick = { voiceChat.stop() }) {
                            Icon(
                                Icons.Filled.Stop,
                                contentDescription = stringResource(R.string.assistant_stop_voice),
                            )
                        }
                    } else if (voiceAvailable) {
                        IconButton(onClick = { launchers.startVoiceChat() }) {
                            Icon(
                                Icons.Filled.Mic,
                                contentDescription = stringResource(R.string.assistant_start_voice),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (submission.submit(
                                    ownerId = ownerId,
                                    text = draft,
                                    attachmentIds = emptyList(),
                                )
                            ) {
                                draft = ""
                            }
                        },
                        enabled = draft.isNotBlank(),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.assistant_send),
                        )
                    }
                }
            }
        }
    }
}

/**
 * One transcript row. Body text comes from per-message hydration — the same source the
 * main chat list reads — because the conversation messages flow emits on list changes,
 * not on streaming or terminal updates. Terminal errors (Participant.ERROR rows, or a
 * failed status) render in the error color so a failed turn never looks like a blank
 * placeholder.
 */
@Composable
private fun AssistantTranscriptLine(viewModel: ChatViewModel, message: ChatMessage) {
    val hydrated by viewModel.messagePayloadHydration
        .observeMessage(message.id)
        .collectAsState(initial = message)
    val row = hydrated ?: message
    val isUser = row.participant == Participant.USER
    val isError = row.participant == Participant.ERROR || row.status == MessageStatus.ERROR
    Text(
        text = stringResource(
            if (isUser) R.string.assistant_role_you else R.string.assistant_role_agora,
        ),
        style = MaterialTheme.typography.labelSmall,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
    Text(
        text = row.text.ifBlank { "…" },
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Card status line: reuses the voice-call strings where they exist, adds two for idle/connecting. */
private fun assistantStatusRes(state: VoiceChatUiState): Int = when (state.phase) {
    VoiceChatPhase.IDLE -> R.string.assistant_status_ready
    VoiceChatPhase.CONNECTING -> R.string.assistant_status_connecting
    VoiceChatPhase.LISTENING, VoiceChatPhase.USER_SPEAKING -> R.string.voice_chat_listening
    VoiceChatPhase.THINKING -> R.string.voice_chat_thinking
    VoiceChatPhase.AI_SPEAKING -> R.string.voice_chat_ai_speaking
}