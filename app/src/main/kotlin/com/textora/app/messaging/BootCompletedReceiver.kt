package com.textora.app.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.textora.app.TextoraApp
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
    val app = context.applicationContext as? TextoraApp ?: return
    val pending = goAsync()
    app.container.appScope.launch {
      try {
        app.container.scheduledMessageManager.rescheduleAllPending()
      } finally {
        pending.finish()
      }
    }
  }
}
