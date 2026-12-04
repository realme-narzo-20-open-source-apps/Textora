package com.textora.app.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.textora.app.TextoraApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MmsDeliverReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
    val app = context.applicationContext as? TextoraApp ?: return
    val pendingResult = goAsync()

    app.container.appScope.launch(Dispatchers.IO) {
      try {
        app.container.smsMmsRepository.refreshNow()
      } finally {
        pendingResult.finish()
      }
    }
  }
}
