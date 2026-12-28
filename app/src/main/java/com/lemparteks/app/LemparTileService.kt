package com.lemparteks.app

import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService

/** Quick Settings Tile: ketuk untuk memunculkan kartu lempar. */
class LemparTileService : TileService() {
    override fun onClick() {
        super.onClick()
        val intent = Intent("com.lemparteks.app.SHORTCUT_CARD").apply {
            component = ComponentName(packageName, "com.lemparteks.app.ShareActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = android.app.PendingIntent.getActivity(
                this, 0, intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                    android.app.PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
