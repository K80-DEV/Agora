package com.newoether.agora.ui.assistant

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import com.newoether.agora.viewmodel.ChatViewModel

/** Extra that marks an explicit assistant launch (the quick-settings tile path). */
const val EXTRA_ASSISTANT_MODE = "com.newoether.agora.extra.ASSISTANT_MODE"

/**
 * Process-wide assistant-mode snapshot state (upstream issue #36). Exactly one window
 * renders the assistant surface at a time, so a plain snapshot state is sufficient;
 * MainActivity updates it from onCreate/onNewIntent and renders through the gate below.
 */
private val assistantModeState = mutableStateOf(false)

/** True when [intent] targets the assistant surface (.AssistantEntry alias or explicit extra). */
internal fun isAssistantLaunch(intent: Intent?): Boolean =
    intent?.getBooleanExtra(EXTRA_ASSISTANT_MODE, false) == true ||
        intent?.component?.className?.endsWith(".AssistantEntry") == true

/** Records whether [intent] opens the assistant surface; called from onCreate/onNewIntent. */
internal fun updateAssistantMode(intent: Intent?) {
    assistantModeState.value = isAssistantLaunch(intent)
}

/**
 * Renders [AssistantCard] while assistant mode is active, otherwise the caller's main
 * content. Hosting the gate here keeps MainActivity within the repository's 800-line
 * source-size ceiling while the assistant surface shares the conversation runtime.
 */
@Composable
internal fun AssistantModeGate(
    viewModel: ChatViewModel,
    onClose: () -> Unit,
    main: @Composable () -> Unit,
) {
    if (assistantModeState.value) {
        AssistantCard(viewModel = viewModel, onClose = onClose)
    } else {
        main()
    }
}