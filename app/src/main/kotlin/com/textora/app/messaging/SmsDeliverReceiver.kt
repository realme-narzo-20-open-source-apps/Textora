package com.textora.app.messaging

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.textora.app.TextoraApp
import com.textora.app.core.DeviceOptimizer
import com.textora.app.data.model.MessageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsDeliverReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
    val app = context.applicationContext as? TextoraApp ?: return
    val pendingResult = goAsync()

    app.container.appScope.launch(Dispatchers.IO) {
      try {
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return@launch

        // Combine multi-part SMS segments by originating address
        val grouped = LinkedHashMap<String, MutableList<android.telephony.SmsMessage>>()
        for (sms in messages) {
          val addr = sms.displayOriginatingAddress ?: sms.originatingAddress.orEmpty()
          if (addr.isNotBlank()) {
            grouped.getOrPut(addr) { mutableListOf() }.add(sms)
          }
        }

        val subId = intent.getIntExtra("subscription", -1)

        for ((address, parts) in grouped) {
          val body = buildString {
            parts.forEach { append(it.displayMessageBody.orEmpty()) }
          }
          val first = parts.first()
          val timestampMs = first.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()

          val isBlocked = app.container.blockedRepository.isBlocked(address)
          val blockUnknown = app.container.settingsStore.settings.value.blockUnknownSenders
          val isKnownContact = app.container.contactsRepository.findContactByAddress(address) != null
          if (isBlocked || (blockUnknown && !isKnownContact && !MessageUtils.isAlphanumericSender(address))) {
            app.container.blockedRepository.logBlockedAttempt(address, body)
            continue
          }

          val threadId = app.container.smsMmsRepository.getOrCreateThreadId(address)
          if (DeviceOptimizer.isDefaultSmsApp(context)) {
            runCatching {
              val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestampMs)
                put(Telephony.Sms.DATE_SENT, first.timestampMillis)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
                put(Telephony.Sms.PROTOCOL, first.protocolIdentifier)
                put(Telephony.Sms.REPLY_PATH_PRESENT, if (first.isReplyPathPresent) 1 else 0)
                put(Telephony.Sms.SERVICE_CENTER, first.serviceCenterAddress)
                if (threadId >= 0L) put(Telephony.Sms.THREAD_ID, threadId)
                if (subId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, subId)
              }
              context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
            }
          }

          val meta = if (threadId >= 0L) {
            app.container.database.conversationMetaDao().getByThreadId(threadId)
          } else {
            null
          }
          if (meta != null && meta.isArchived && app.container.settingsStore.settings.value.autoUnarchiveOnMessage) {
            app.container.smsMmsRepository.setArchived(threadId, address, false)
          }

          if (meta?.isMuted != true) {
            val contact = app.container.contactsRepository.findContactByAddress(address)
            val displayName = contact?.displayName?.takeIf { it.isNotBlank() }
              ?: MessageUtils.formatDisplayAddress(address)
            app.container.notificationManager.showIncomingMessageNotification(
              threadId = threadId,
              address = address,
              displayName = displayName,
              body = body,
              timestampMs = timestampMs,
            )
          }
        }
        app.container.smsMmsRepository.refreshNow()
      } finally {
        pendingResult.finish()
      }
    }
  }
}
