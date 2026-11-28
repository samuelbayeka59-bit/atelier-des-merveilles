package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AtelierNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            val state = AtelierNotificationManager.loadState(context)
            if (!state.masterEnabled) return

            val rawType = intent.getStringExtra(AtelierNotificationManager.EXTRA_NOTIF_TYPE) ?: return
            val type = runCatching { AtelierNotificationType.valueOf(rawType) }.getOrNull() ?: return
            if (!state.isTypeEnabled(type)) return

            val levelNumber = intent.getIntExtra(AtelierNotificationManager.EXTRA_LEVEL_NUM, 1)
            val playerName = intent.getStringExtra(AtelierNotificationManager.EXTRA_PLAYER_NAME) ?: "Architecte"
            AtelierNotificationManager.showNotificationNow(
                context = context,
                type = type,
                levelNumber = levelNumber,
                playerName = playerName
            )
        }
    }
}
