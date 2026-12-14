package com.newoether.agora.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.newoether.agora.R
import com.newoether.agora.model.ChatMessage
import com.newoether.agora.model.MessageStatus
import com.newoether.agora.model.Participant
import com.newoether.agora.speech.VoiceCallService
import com.newoether.agora.ui.chat.bottombar.rememberVoiceChatLaunchers
import com.newoether.agora.viewmodel.ChatViewModel
import com.newoether.agora.viewmodel.NEW_CHAT_WORKSPACE_ID
import com.newoether.agora.viewmodel.VoiceChatPhase
import com.newoether.agora.viewmodel.VoiceChatUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The device assistant surface (upstream issue #36): a compact card floating over the app that
 * summoned it, hosted by AssistantActivity with its own [ChatViewModel] on the process-scoped
 * conversation runtime. Voice runs through the existing full-duplex Voice Chat engine and text
 * through the composer submission path.
 *
 * Lifetime: dismissing the card clears its ViewModel, which releases any Voice Chat it opened.
 * A text turn already accepted keeps generating in the runtime; [onOpenInApp] continues the same
 * conversation in the full app (also the way to answer tool prompts the card does not render).
 */
@Composable
fun AssistantCard(
    viewModel: ChatViewModel,
    onClose: () -> Unit,
    onOpenInApp: (conversationId: String?) -> Unit,
) {
    val voiceChat = viewModel.voiceChat
    val voiceState by voiceChat.uiState.collectAsState()
    val voiceAvailable by voiceChat.isAvailable.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val currentConversationId by viewModel.currentConversationId.collectAsState()
    val isNewChatMode by viewModel.isNewChatMode.collectAsState()
    val submission = viewModel.conversationComposerSubmission

    // Same owner rule the chat screen uses: the new-chat workspace until a real
    // conversation exists, then that conversation's id.
    val ownerId = if (isNewChatMode) NEW_CHAT_WORKSPACE_ID
    else currentConversationId ?: NEW_CHAT_WORKSPACE_ID

    val launchers = rememberVoiceChatLaunchers(voiceChat = voiceChat, ownerId = ownerId)
    // The process has one call notification slot (VoiceCallService); a call already open in the
    // main window keeps the mic, and the card stays text-only rather than opening a second call.
    val voiceBusyElsewhere = !voiceState.isSessionOpen && VoiceCallService.isCallActive

    // Summoning the card starts listening once per window when the speech stack is ready.
    // Saveable so stopping voice and then rotating does not reopen the mic on its own.
    var autoVoiceConsumed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(voiceAvailable) {
        if (!autoVoiceConsumed && voiceAvailable && !voiceState.isSessionOpen && !VoiceCallService.isCallActive) {
            autoVoiceConsumed = true
            launchers.startVoiceChat()
        }
    }

    // Errors (missing model or key, denied microphone) arrive as snackbar events; without a host
    // here a failed send would look like nothing happened.
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        var shown: Job? = null
        viewModel.snackbarMessage.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            shown?.cancel()
            shown = launch {
                val result = snackbarHostState.showSnackbar(
                    message = event.message,
                    actionLabel = event.actionLabel,
                    duration = if (event.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) event.onAction?.invoke()
            }
        }
    }

    val transcript = messages
        .filter {
            it.participant == Participant.USER ||
                it.participant == Participant.MODEL ||
                it.participant == Participant.ERROR
        }
        .takeLast(6)
    val transcriptScroll = rememberScrollState()
    // Keyed on the scroll extent, not the row count: the count stops changing once six rows are
    // shown, and a streaming reply grows its row without adding one.
    LaunchedEffect(transcriptScroll.maxValue) { transcriptScroll.scrollTo(transcriptScroll.maxValue) }

    var draft by rememberSaveable { mutableStateOf("") }
    val send = {
        if (draft.isNotBlank() && submission.submit(ownerId = ownerId, text = draft, attachmentIds = emptyList())) {
            draft = ""
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            ),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            SnackbarHost(snackbarHostState, modifier = Modifier.fillMaxWidth())
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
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
                        IconButton(onClick = { onOpenInApp(currentConversationId.takeUnless { isNewChatMode }) }) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = stringResource(R.string.assistant_open_in_app),
                            )
                        }
                        IconButton(onClick = onClose) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.assistant_close))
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
                            transcript.forEach { message -> AssistantTranscriptLine(viewModel, message) }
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
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send() }),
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
                                Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.assistant_stop_voice))
                            }
                        } else if (voiceAvailable && !voiceBusyElsewhere) {
                            IconButton(onClick = { launchers.startVoiceChat() }) {
                                Icon(Icons.Filled.Mic, contentDescription = stringResource(R.string.assistant_start_voice))
                            }
                        }
                        if (isLoading && !voiceState.isSessionOpen) {
                            // A typed turn is generating: offer Stop, as the main composer does.
                            IconButton(onClick = { viewModel.stopGeneration() }) {
                                Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.assistant_stop_reply))
                            }
                        } else {
                            IconButton(onClick = send, enabled = draft.isNotBlank()) {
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
