package com.textora.app.messaging

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.textora.app.MainActivity
import com.textora.app.R
import com.textora.app.data.model.OtpExtractor

class MessageNotificationManager(private val context: Context) {

  private val manager: NotificationManagerCompat = NotificationManagerCompat.from(context)

  init {
    ensureChannels()
  }

  private fun ensureChannels() {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val incoming = NotificationChannel(
      CHANNEL_INCOMING,
      "Messages",
      NotificationManager.IMPORTANCE_HIGH,
    ).apply {
      description = "Incoming SMS and MMS notifications"
      enableVibration(true)
      setShowBadge(true)
    }
    val status = NotificationChannel(
      CHANNEL_STATUS,
      "Message Status",
      NotificationManager.IMPORTANCE_DEFAULT,
    ).apply {
      description = "Scheduled sends and delivery notices"
    }
    nm.createNotificationChannel(incoming)
    nm.createNotificationChannel(status)
  }

  fun showIncomingMessageNotification(
    threadId: Long,
    address: String,
    displayName: String,
    body: String,
    timestampMs: Long,
  ) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      return
    }

    val notificationId = notificationIdForThread(threadId, address)
    val openIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
      putExtra(MainActivity.EXTRA_ADDRESS, address)
      putExtra(MainActivity.EXTRA_DISPLAY_NAME, displayName)
    }
    val openPi = PendingIntent.getActivity(
      context,
      notificationId,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val sender = Person.Builder()
      .setName(displayName)
      .setKey(address)
      .build()
    val style = NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
      .addMessage(body, timestampMs, sender)

    val builder = NotificationCompat.Builder(context, CHANNEL_INCOMING)
      .setSmallIcon(R.drawable.ic_message_notification)
      .setStyle(style)
      .setContentTitle(displayName)
      .setContentText(body)
      .setContentIntent(openPi)
      .setAutoCancel(true)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_MESSAGE)

    // Direct Reply action (FLAG_MUTABLE required for RemoteInput)
    val remoteInput = RemoteInput.Builder(MessageActionReceiver.KEY_DIRECT_REPLY_TEXT)
      .setLabel("Reply")
      .build()
    val replyIntent = Intent(context, MessageActionReceiver::class.java).apply {
      action = MessageActionReceiver.ACTION_DIRECT_REPLY
      putExtra(MessageActionReceiver.EXTRA_THREAD_ID, threadId)
      putExtra(MessageActionReceiver.EXTRA_ADDRESS, address)
      putExtra(MessageActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
    }
    val replyPi = PendingIntent.getBroadcast(
      context,
      notificationId + 10_000,
      replyIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )
    builder.addAction(
      NotificationCompat.Action.Builder(0, "Reply", replyPi)
        .addRemoteInput(remoteInput)
        .setAllowGeneratedReplies(true)
        .build(),
    )

    // Mark Read action
    val markReadIntent = Intent(context, MessageActionReceiver::class.java).apply {
      action = MessageActionReceiver.ACTION_MARK_READ
      putExtra(MessageActionReceiver.EXTRA_THREAD_ID, threadId)
      putExtra(MessageActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
    }
    val markReadPi = PendingIntent.getBroadcast(
      context,
      notificationId + 20_000,
      markReadIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    builder.addAction(0, "Mark read", markReadPi)

    // One-tap Copy OTP action if detected
    val otp = OtpExtractor.extractOtp(body)
    if (otp != null) {
      val copyIntent = Intent(context, MessageActionReceiver::class.java).apply {
        action = MessageActionReceiver.ACTION_COPY_OTP
        putExtra(MessageActionReceiver.EXTRA_OTP_CODE, otp)
        putExtra(MessageActionReceiver.EXTRA_THREAD_ID, threadId)
        putExtra(MessageActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
      }
      val copyPi = PendingIntent.getBroadcast(
        context,
        notificationId + 30_000,
        copyIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      builder.addAction(0, "Copy $otp", copyPi)
    }

    runCatching { manager.notify(notificationId, builder.build()) }
  }

  fun showScheduledErrorNotification(address: String, displayName: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    val openIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openPi = PendingIntent.getActivity(
      context,
      9001,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(context, CHANNEL_STATUS)
      .setSmallIcon(R.drawable.ic_message_notification)
      .setContentTitle("Scheduled message failed")
      .setContentText("Could not send scheduled message to $displayName ($address)")
      .setContentIntent(openPi)
      .setAutoCancel(true)
      .build()
    runCatching { manager.notify(9001, notification) }
  }

  fun cancelThreadNotification(threadId: Long, address: String = "") {
    manager.cancel(notificationIdForThread(threadId, address))
  }

  fun notificationIdForThread(threadId: Long, address: String): Int {
    return if (threadId >= 0L) {
      (threadId.hashCode() and 0x0FFFFFFF) + 100
    } else {
      (address.hashCode() and 0x0FFFFFFF) + 100
    }
  }

  companion object {
    const val CHANNEL_INCOMING = "textora_incoming_messages"
    const val CHANNEL_STATUS = "textora_message_status"
  }
}
