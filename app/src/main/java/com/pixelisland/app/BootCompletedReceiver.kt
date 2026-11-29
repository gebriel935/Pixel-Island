package com.pixelisland.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val shouldStart = IslandStateRepository.isUserServiceEnabledInPrefs(ctx)
            if (shouldStart && Settings.canDrawOverlays(ctx)) {
                runCatching {
                    val serviceIntent = Intent(ctx, IslandOverlayService::class.java)
                    ctx.startForegroundService(serviceIntent)
                }
            }
        }
    }
}
