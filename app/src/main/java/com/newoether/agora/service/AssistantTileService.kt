package com.newoether.agora.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.newoether.agora.AssistantActivity

/**
 * Quick Settings tile for device assistant mode (upstream issue #36): summons the assistant card
 * over whatever app is in front and collapses the shade.
 *
 * On Android 14+ the Intent overload of startActivityAndCollapse throws
 * UnsupportedOperationException for apps targeting API 34+, so only the PendingIntent overload is
 * used there. A locked device is unlocked first: the card is not shown over the keyguard.
 */
class AssistantTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        // A launcher tile, not a toggle: always shown as available but inactive.
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::launchAssistant) else launchAssistant()
    }

    private fun launchAssistant() {
        val intent = assistantLaunchIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }

    internal companion object {
        /** Explicit launch of the assistant window in its own task. */
        fun assistantLaunchIntent(context: Context): Intent =
            Intent(context, AssistantActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
