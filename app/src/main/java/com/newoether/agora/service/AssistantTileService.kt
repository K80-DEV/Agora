package com.newoether.agora.service

import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import com.newoether.agora.MainActivity
import com.newoether.agora.ui.assistant.EXTRA_ASSISTANT_MODE

/**
 * Quick Settings tile for device assistant mode (upstream issue #36): summons the
 * assistant card over whatever app is in front. Launches through the
 * `.AssistantEntry` alias so the window uses the transparent overlay theme, and
 * collapses the panel where the platform supports it.
 */
class AssistantTileService : TileService() {
    override fun onClick() {
        val intent = Intent(this, MainActivity::class.java).apply {
            component = ComponentName(packageName, "com.newoether.agora.AssistantEntry")
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
            putExtra(EXTRA_ASSISTANT_MODE, true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(intent)
        } else {
            @Suppress("DEPRECATION")
            startActivity(intent)
        }
    }
}