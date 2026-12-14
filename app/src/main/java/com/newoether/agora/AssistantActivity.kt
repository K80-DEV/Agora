package com.newoether.agora

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.newoether.agora.data.SettingsManager
import com.newoether.agora.phone.PhoneOverlayTheme
import com.newoether.agora.service.AppForegroundTracker
import com.newoether.agora.ui.assistant.AssistantCard
import com.newoether.agora.util.appLocaleFor
import com.newoether.agora.util.withAppLocale
import com.newoether.agora.viewmodel.ChatViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Device assistant entry (upstream issue #36): the target of ACTION_ASSIST / VOICE_COMMAND and of
 * the Quick Settings tile. Declaring ACTION_ASSIST is what lists Agora under Settings > Default
 * apps > Digital assistant app.
 *
 * A separate activity rather than an alias of [MainActivity] because an activity-alias always
 * inherits its target's theme, launch mode and task affinity: the alias opened an opaque window
 * inside Agora's own task, routed into the user's existing MainActivity through CLEAR_TOP, and
 * finishing the card finished the main app. Like PhoneBackgroundActivity, this window runs in its
 * own empty-affinity task with a translucent theme, so the summoning app stays visible underneath
 * and Recents never shows it.
 *
 * Each summon gets its own [ChatViewModel], so the card always starts in a new chat and never
 * appends to whatever conversation the main window has open. Dismissing the card ends any Voice
 * Chat it opened (the ViewModel is cleared); a text reply already accepted keeps generating in the
 * process-scoped runtime and can be continued with "Open in Agora".
 */
class AssistantActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val langCode = runBlocking { SettingsManager(newBase).appLanguage.first() }
        appLocaleFor(langCode)?.let { java.util.Locale.setDefault(it) }
        super.attachBaseContext(newBase.withAppLocale(langCode))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val agoraApplication = application as AgoraApplication
        lifecycleScope.launch {
            // A blocked database or an unfinished onboarding needs the full app's own screens.
            val container = agoraApplication.awaitContainer()
            val onboarded = container != null &&
                SettingsManager(applicationContext).onboardingCompleted.first()
            if (container == null || !onboarded) {
                openInApp(conversationId = null)
                return@launch
            }
            val viewModel = ViewModelProvider(this@AssistantActivity, container.chatViewModelFactory())[
                ChatViewModel::class.java,
            ]
            setContent {
                PhoneOverlayTheme(container.settingsRepository) {
                    AssistantCard(
                        viewModel = viewModel,
                        onClose = ::finish,
                        onOpenInApp = ::openInApp,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppForegroundTracker.setInForeground(true)
    }

    override fun onPause() {
        super.onPause()
        AppForegroundTracker.setInForeground(false)
    }

    override fun onStop() {
        // An assistant is transient: leaving for another app, Home or screen-off dismisses it
        // instead of leaving an invisible task that still holds the microphone.
        if (!isFinishing && !isChangingConfigurations) finish()
        super.onStop()
    }

    /** Hands off to the full app, on [conversationId] when the card already started one. */
    private fun openInApp(conversationId: String?) {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        conversationId?.let { intent.putExtra(MainActivity.EXTRA_CONVERSATION_ID, it) }
        startActivity(intent)
        finish()
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, android.R.anim.fade_out)
    }
}
