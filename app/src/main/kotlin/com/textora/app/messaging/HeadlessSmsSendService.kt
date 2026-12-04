package com.textora.app.messaging

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import com.textora.app.TextoraApp
import kotlinx.coroutines.launch

class HeadlessSmsSendService : Service() {

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
      val recipients = intent.data?.schemeSpecificPart.orEmpty()
      val message = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
      val app = application as? TextoraApp
      if (app != null && recipients.isNotBlank() && message.isNotBlank()) {
        app.container.appScope.launch {
          try {
            recipients.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { addr ->
              app.container.smsMmsRepository.sendSms(addr, message)
            }
          } finally {
            stopSelf(startId)
          }
        }
        return START_NOT_STICKY
      }
    }
    stopSelf(startId)
    return START_NOT_STICKY
  }
}
