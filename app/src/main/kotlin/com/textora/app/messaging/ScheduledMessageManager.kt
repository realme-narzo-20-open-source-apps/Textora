package com.textora.app.messaging

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.textora.app.data.local.ScheduledMessageDao
import com.textora.app.data.local.ScheduledMessageEntity
import com.textora.app.data.repository.SendSmsResult
import com.textora.app.data.repository.SmsMmsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ScheduledMessageManager(
  private val context: Context,
  private val scheduledMessageDao: ScheduledMessageDao,
  private val smsMmsRepository: SmsMmsRepository,
  private val notificationManager: MessageNotificationManager,
) {

  suspend fun schedule(
    threadId: Long,
    address: String,
    displayName: String,
    body: String,
    subId: Int,
    scheduledAtMs: Long,
  ): Long = withContext(Dispatchers.IO) {
    val entity = ScheduledMessageEntity(
      threadId = threadId,
      address = address,
      displayName = displayName,
      body = body.trim(),
      subId = subId,
      scheduledAtMs = scheduledAtMs,
      status = ScheduledMessageEntity.STATUS_PENDING,
    )
    val id = scheduledMessageDao.upsert(entity)
    setAlarm(id, scheduledAtMs)
    id
  }

  suspend fun cancel(id: Long) = withContext(Dispatchers.IO) {
    cancelAlarm(id)
    scheduledMessageDao.updateStatus(id, ScheduledMessageEntity.STATUS_CANCELLED)
  }

  suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
    cancelAlarm(id)
    scheduledMessageDao.deleteById(id)
  }

  suspend fun rescheduleAllPending() = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val pending = scheduledMessageDao.getPending()
    for (item in pending) {
      if (item.scheduledAtMs <= now) {
        sendScheduledById(item.id)
      } else {
        setAlarm(item.id, item.scheduledAtMs)
      }
    }
  }

  suspend fun sendScheduledById(id: Long) = withContext(Dispatchers.IO) {
    val item = scheduledMessageDao.getById(id) ?: return@withContext
    if (item.status != ScheduledMessageEntity.STATUS_PENDING) return@withContext

    when (smsMmsRepository.sendSms(item.address, item.body, item.subId)) {
      is SendSmsResult.Sent -> {
        scheduledMessageDao.updateStatus(id, ScheduledMessageEntity.STATUS_SENT)
      }
      is SendSmsResult.Error -> {
        scheduledMessageDao.updateStatus(id, ScheduledMessageEntity.STATUS_FAILED)
        notificationManager.showScheduledErrorNotification(item.address, item.displayName)
      }
    }
  }

  private fun setAlarm(id: Long, triggerAtMs: Long) {
    val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val pi = buildAlarmPendingIntent(id)
    runCatching {
      am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
    }
  }

  private fun cancelAlarm(id: Long) {
    val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    am.cancel(buildAlarmPendingIntent(id))
  }

  private fun buildAlarmPendingIntent(id: Long): PendingIntent {
    val intent = Intent(context, MessageActionReceiver::class.java).apply {
      action = MessageActionReceiver.ACTION_SEND_SCHEDULED
      putExtra(MessageActionReceiver.EXTRA_SCHEDULED_ID, id)
    }
    return PendingIntent.getBroadcast(
      context,
      50_000 + (id and 0x7FFF).toInt(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
