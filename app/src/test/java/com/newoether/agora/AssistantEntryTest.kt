package com.newoether.agora

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.service.quicksettings.TileService
import com.newoether.agora.service.AssistantTileService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Pins the device assistant entry contract (upstream issue #36): the system assist and voice-command
 * intents reach a dedicated translucent activity in its own task, never MainActivity.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AssistantEntryTest {
    private val context get() = RuntimeEnvironment.getApplication()

    private fun handlers(action: String): List<String> =
        context.packageManager
            .queryIntentActivities(Intent(action).setPackage(context.packageName), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.name }

    private fun assistantInfo(): ActivityInfo =
        context.packageManager.getActivityInfo(ComponentName(context, AssistantActivity::class.java), 0)

    @Test fun assistAndVoiceCommandResolveOnlyToTheAssistantActivity() {
        for (action in listOf(Intent.ACTION_ASSIST, Intent.ACTION_VOICE_COMMAND)) {
            assertEquals(action, listOf(AssistantActivity::class.java.name), handlers(action))
        }
    }

    @Test fun assistantRunsInItsOwnTranslucentTaskOutsideRecents() {
        val info = assistantInfo()
        assertNotEquals(context.packageName, info.taskAffinity)
        assertTrue(info.flags and ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS != 0)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, info.launchMode)
        assertEquals(R.style.Theme_Agora_Translucent, info.theme)
    }

    @Test fun quickSettingsTileIsDeclaredAndLaunchesTheAssistantInANewTask() {
        val tiles = context.packageManager
            .queryIntentServices(Intent(TileService.ACTION_QS_TILE).setPackage(context.packageName), 0)
            .map { it.serviceInfo.name }
        assertTrue(tiles.contains(AssistantTileService::class.java.name))

        val launch = AssistantTileService.assistantLaunchIntent(context)
        assertEquals(AssistantActivity::class.java.name, launch.component?.className)
        assertTrue(launch.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }
}
