package com.textora.app.messaging

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import android.widget.Toast
import androidx.core.app.RemoteInput
import com.textora.app.TextoraApp
import com.textora.app.core.DeviceOptimizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MessageActionReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    val app = context.applicationContext as? TextoraApp ?: return

    when (action) {
      ACTION_SMS_SENT -> {
        val smsUriStr = intent.getStringExtra(EXTRA_SMS_URI)
        val ok = resultCode == Activity.RESULT_OK
        val pending = goAsync()
        app.container.appScope.launch(Dispatchers.IO) {
          try {
            if (!smsUriStr.isNullOrBlank() && DeviceOptimizer.isDefaultSmsApp(context)) {
              val values = ContentValues().apply {
                put(
                  Telephony.Sms.TYPE,
                  if (ok) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_FAILED,
                )
              }
              runCatching {
                context.contentResolver.update(Uri.parse(smsUriStr), values, null, null)
              }
            }
            app.container.smsMmsRepository.refreshNow()
          } finally {
            pending.finish()
          }
        }
      }

      ACTION_SMS_DELIVERED -> {
        val smsUriStr = intent.getStringExtra(EXTRA_SMS_URI)
        val ok = resultCode == Activity.RESULT_OK
        val pending = goAsync()
        app.container.appScope.launch(Dispatchers.IO) {
          try {
            if (!smsUriStr.isNullOrBlank() && DeviceOptimizer.isDefaultSmsApp(context)) {
              val values = ContentValues().apply {
                put(
                  Telephony.Sms.STATUS,
                  if (ok) Telephony.Sms.STATUS_COMPLETE else Telephony.Sms.STATUS_FAILED,
                )
              }
              runCatching {
                context.contentResolver.update(Uri.parse(smsUriStr), values, null, null)
              }
            }
            app.container.smsMmsRepository.refreshNow()
          } finally {
            pending.finish()
          }
        }
      }

      ACTION_DIRECT_REPLY -> {
        val replyText = RemoteInput.getResultsFromIntent(intent)
          ?.getCharSequence(KEY_DIRECT_REPLY_TEXT)?.toString()?.trim().orEmpty()
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (replyText.isNotEmpty() && address.isNotBlank()) {
          val pending = goAsync()
          app.container.appScope.launch(Dispatchers.IO) {
            try {
              app.container.smsMmsRepository.sendSms(address, replyText)
              if (threadId >= 0L) {
                app.container.smsMmsRepository.markThreadRead(threadId)
              }
              if (notifId >= 0) {
                app.container.notificationManager.cancelThreadNotification(threadId, address)
              }
            } finally {
              pending.finish()
            }
          }
        }
      }

      ACTION_MARK_READ -> {
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        val pending = goAsync()
        app.container.appScope.launch(Dispatchers.IO) {
          try {
            if (threadId >= 0L) {
              app.container.smsMmsRepository.markThreadRead(threadId)
            }
            app.container.notificationManager.cancelThreadNotification(threadId)
          } finally {
            pending.finish()
          }
        }
      }

      ACTION_COPY_OTP -> {
        val otp = intent.getStringExtra(EXTRA_OTP_CODE).orEmpty()
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        if (otp.isNotEmpty()) {
          val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
          cm?.setPrimaryClip(ClipData.newPlainText("Verification code", otp))
          Toast.makeText(context, "Copied $otp", Toast.LENGTH_SHORT).show()
        }
        val pending = goAsync()
        app.container.appScope.launch(Dispatchers.IO) {
          try {
            if (threadId >= 0L) {
              app.container.smsMmsRepository.markThreadRead(threadId)
            }
            app.container.notificationManager.cancelThreadNotification(threadId)
          } finally {
            pending.finish()
          }
        }
      }

      ACTION_SEND_SCHEDULED -> {
        val id = intent.getLongExtra(EXTRA_SCHEDULED_ID, -1L)
        if (id >= 0L) {
          val pending = goAsync()
          app.container.appScope.launch(Dispatchers.IO) {
            try {
              app.container.scheduledMessageManager.sendScheduledById(id)
            } finally {
              pending.finish()
            }
          }
        }
      }
    }
  }

  companion object {
    const val ACTION_SMS_SENT = "com.textora.app.ACTION_SMS_SENT"
    const val ACTION_SMS_DELIVERED = "com.textora.app.ACTION_SMS_DELIVERED"
    const val ACTION_DIRECT_REPLY = "com.textora.app.ACTION_DIRECT_REPLY"
    const val ACTION_MARK_READ = "com.textora.app.ACTION_MARK_READ"
    const val ACTION_COPY_OTP = "com.textora.app.ACTION_COPY_OTP"
    const val ACTION_SEND_SCHEDULED = "com.textora.app.ACTION_SEND_SCHEDULED"

    const val EXTRA_SMS_URI = "extra_sms_uri"
    const val EXTRA_THREAD_ID = "extra_thread_id"
    const val EXTRA_ADDRESS = "extra_address"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_OTP_CODE = "extra_otp_code"
    const val EXTRA_SCHEDULED_ID = "extra_scheduled_id"
    const val KEY_DIRECT_REPLY_TEXT = "key_direct_reply_text"
  }
}
