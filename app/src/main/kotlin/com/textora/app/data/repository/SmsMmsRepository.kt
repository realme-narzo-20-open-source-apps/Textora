package com.textora.app.data.repository

import android.Manifest
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.textora.app.core.DeviceOptimizer
import com.textora.app.data.local.AppDatabase
import com.textora.app.data.local.ConversationMetaEntity
import com.textora.app.data.local.SettingsStore
import com.textora.app.data.local.StarredMessageEntity
import com.textora.app.data.model.ChatMessage
import com.textora.app.data.model.ConversationSummary
import com.textora.app.data.model.MessageCategory
import com.textora.app.data.model.MessageClassifier
import com.textora.app.data.model.MessageDirection
import com.textora.app.data.model.MessageSearchHit
import com.textora.app.data.model.MessageStatus
import com.textora.app.data.model.MessageUtils
import com.textora.app.data.model.OtpExtractor
import com.textora.app.data.model.SmsAttachment
import com.textora.app.messaging.MessageActionReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SendSmsResult {
  data class Sent(val threadId: Long) : SendSmsResult
  data class Error(val message: String) : SendSmsResult
}

class SmsMmsRepository(
  private val context: Context,
  private val database: AppDatabase,
  private val contactsRepository: ContactsRepository,
  private val blockedRepository: BlockedRepository,
  private val simRepository: SimRepository,
  private val settingsStore: SettingsStore,
  private val scope: CoroutineScope,
  private val messagePageLimit: Int = 250,
) {

  // Null until the first provider query finishes, so screens can tell "no conversations" from
  // "not loaded yet" instead of flashing an empty state on cold start.
  private val _rawThreads = MutableStateFlow<List<RawThreadHead>?>(null)
  private val _conversations = MutableStateFlow<List<ConversationSummary>>(emptyList())
  val conversations: StateFlow<List<ConversationSummary>> = _conversations.asStateFlow()

  private val _hasLoadedOnce = MutableStateFlow(false)
  val hasLoadedOnce: StateFlow<Boolean> = _hasLoadedOnce.asStateFlow()

  private val _hasSmsPermission = MutableStateFlow(checkReadSmsPermission())
  val hasSmsPermission: StateFlow<Boolean> = _hasSmsPermission.asStateFlow()

  // Bump counter whenever SMS/MMS provider changes so active thread screens reload automatically
  private val _providerRevision = MutableStateFlow(0L)
  val providerRevision: StateFlow<Long> = _providerRevision.asStateFlow()

  private var observerRegistered = false
  private var refreshJob: Job? = null

  private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
    override fun onChange(selfChange: Boolean) {
      scheduleRefresh()
    }
  }

  init {
    scope.launch {
      combine(
        _rawThreads,
        contactsRepository.contacts,
        database.conversationMetaDao().observeAll(),
        blockedRepository.blockedSenders,
        settingsStore.settings,
      ) { raw, _, metas, blocked, settings ->
        val enriched = buildConversations(
          raw.orEmpty(),
          metas,
          blocked.map { it.normalizedKey }.toSet(),
          settings.otpDetectionEnabled,
        )
        (raw != null) to enriched
      }.collect { (loaded, enriched) ->
        _conversations.value = enriched
        if (loaded) _hasLoadedOnce.value = true
      }
    }
  }

  fun checkReadSmsPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
      PackageManager.PERMISSION_GRANTED

  fun checkSendSmsPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
      PackageManager.PERMISSION_GRANTED

  fun onPermissionsUpdated() {
    val granted = checkReadSmsPermission()
    _hasSmsPermission.value = granted
    if (granted) {
      registerObserverIfNeeded()
      refresh()
    } else {
      _rawThreads.value = emptyList()
    }
  }

  private fun registerObserverIfNeeded() {
    if (observerRegistered || !checkReadSmsPermission()) return
    runCatching {
      context.contentResolver.registerContentObserver(
        Telephony.MmsSms.CONTENT_URI,
        true,
        contentObserver,
      )
      context.contentResolver.registerContentObserver(
        Telephony.Sms.CONTENT_URI,
        true,
        contentObserver,
      )
      observerRegistered = true
    }
  }

  private fun scheduleRefresh() {
    refreshJob?.cancel()
    refreshJob = scope.launch {
      delay(250L)
      refreshNow()
    }
  }

  /** Reloads conversations; returns the running job, or null when SMS access is missing. */
  fun refresh(): Job? {
    val granted = checkReadSmsPermission()
    _hasSmsPermission.value = granted
    if (!granted) {
      _rawThreads.value = emptyList()
      return null
    }
    registerObserverIfNeeded()
    return scope.launch {
      refreshNow()
    }
  }

  suspend fun refreshNow() {
    if (!checkReadSmsPermission()) return
    val loaded = withContext(Dispatchers.IO) { queryConversationHeads() }
    _rawThreads.value = loaded
    _providerRevision.value += 1L
  }

  fun notifyProviderChanged() {
    scheduleRefresh()
  }

  private fun buildConversations(
    raw: List<RawThreadHead>,
    metas: List<ConversationMetaEntity>,
    blockedKeys: Set<String>,
    otpDetectionEnabled: Boolean,
  ): List<ConversationSummary> {
    if (raw.isEmpty()) return emptyList()
    val metaByThread = metas.associateBy { it.threadId }
    val contactsMap = contactsRepository.contactsByMatchingKey()
    val sims = simRepository.getActiveSims()

    return raw.mapNotNull { head ->
      val meta = metaByThread[head.threadId]
      // A thread with no messages is only worth listing when it holds an unsent draft.
      val isDraftOnly = head.messageCount <= 0
      if (isDraftOnly && meta?.draftText.isNullOrBlank()) return@mapNotNull null
      val key = MessageUtils.matchingKey(head.address)
      val contact = if (key.isNotEmpty()) contactsMap[key] else null
      val displayName = contact?.displayName?.takeIf { it.isNotBlank() }
        ?: MessageUtils.formatDisplayAddress(head.address)
      val isBlocked = key.isNotEmpty() && blockedKeys.contains(key)
      val category = MessageClassifier.classify(head.address, head.snippet)
      val otp = if (otpDetectionEnabled && head.isLatestIncoming) {
        OtpExtractor.extractOtp(head.snippet)
      } else {
        null
      }
      val simLabel = simRepository.simLabelForSubId(head.subId, sims)

      ConversationSummary(
        threadId = head.threadId,
        address = head.address,
        normalizedKey = key,
        displayName = displayName,
        photoUri = contact?.photoUri,
        contactId = contact?.id ?: -1L,
        snippet = head.snippet.ifBlank { if (head.hasMms) "MMS attachment" else "" },
        timestampMs = if (isDraftOnly) meta?.updatedAt ?: head.timestampMs else head.timestampMs,
        unreadCount = head.unreadCount,
        messageCount = head.messageCount,
        isPinned = meta?.isPinned ?: false,
        isArchived = meta?.isArchived ?: false,
        isMuted = meta?.isMuted ?: false,
        isBlocked = isBlocked,
        category = category,
        detectedOtp = otp,
        simLabel = simLabel,
        hasMms = head.hasMms,
        draftText = meta?.draftText.orEmpty(),
      )
    }.sortedWith(
      compareByDescending<ConversationSummary> { it.isPinned }
        .thenByDescending { it.timestampMs },
    )
  }

  suspend fun getOrCreateThreadId(address: String): Long = withContext(Dispatchers.IO) {
    val clean = address.trim()
    if (clean.isEmpty()) return@withContext -1L
    runCatching {
      Telephony.Threads.getOrCreateThreadId(context, clean)
    }.getOrElse {
      // Fallback: check existing loaded threads
      val key = MessageUtils.matchingKey(clean)
      _rawThreads.value.orEmpty().firstOrNull { MessageUtils.matchingKey(it.address) == key }?.threadId ?: -1L
    }
  }

  suspend fun loadMessagesForThread(
    threadId: Long,
    addressHint: String = "",
    limit: Int = messagePageLimit,
  ): List<ChatMessage> = withContext(Dispatchers.IO) {
    if (!checkReadSmsPermission() || threadId < 0L) return@withContext emptyList()

    val sims = simRepository.getActiveSims()
    val messages = ArrayList<ChatMessage>(64)

    // 1. Load SMS for thread
    val smsProjection = arrayOf(
      Telephony.Sms._ID,
      Telephony.Sms.THREAD_ID,
      Telephony.Sms.ADDRESS,
      Telephony.Sms.BODY,
      Telephony.Sms.DATE,
      Telephony.Sms.TYPE,
      Telephony.Sms.STATUS,
      Telephony.Sms.READ,
      Telephony.Sms.SUBSCRIPTION_ID,
    )
    runCatching {
      context.contentResolver.query(
        Telephony.Sms.CONTENT_URI,
        smsProjection,
        "${Telephony.Sms.THREAD_ID} = ?",
        arrayOf(threadId.toString()),
        "${Telephony.Sms.DATE} DESC LIMIT $limit",
      )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
        val addrCol = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
        val bodyCol = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
        val dateCol = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
        val typeCol = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
        val statusCol = cursor.getColumnIndexOrThrow(Telephony.Sms.STATUS)
        val readCol = cursor.getColumnIndexOrThrow(Telephony.Sms.READ)
        val subCol = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

        while (cursor.moveToNext()) {
          val id = cursor.getLong(idCol)
          val addr = cursor.getString(addrCol).orEmpty().ifBlank { addressHint }
          val body = cursor.getString(bodyCol).orEmpty()
          val date = cursor.getLong(dateCol)
          val type = cursor.getInt(typeCol)
          val rawStatus = cursor.getInt(statusCol)
          val isRead = cursor.getInt(readCol) != 0
          val subId = if (subCol >= 0) cursor.getInt(subCol) else -1

          val direction = if (type == Telephony.Sms.MESSAGE_TYPE_INBOX) {
            MessageDirection.INCOMING
          } else {
            MessageDirection.OUTGOING
          }
          val status = when {
            direction == MessageDirection.INCOMING -> MessageStatus.RECEIVED
            type == Telephony.Sms.MESSAGE_TYPE_FAILED -> MessageStatus.FAILED
            type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || type == Telephony.Sms.MESSAGE_TYPE_QUEUED -> MessageStatus.SENDING
            rawStatus == Telephony.Sms.STATUS_COMPLETE -> MessageStatus.DELIVERED
            else -> MessageStatus.SENT
          }

          messages += ChatMessage(
            messageKey = "sms_$id",
            providerId = id,
            threadId = threadId,
            address = addr,
            body = body,
            timestampMs = date,
            direction = direction,
            status = status,
            isRead = isRead,
            isMms = false,
            subId = subId,
            simLabel = simRepository.simLabelForSubId(subId, sims),
          )
        }
      }
    }

    // 2. Load MMS for thread
    val mmsProjection = arrayOf(
      Telephony.Mms._ID,
      Telephony.Mms.DATE,
      Telephony.Mms.MESSAGE_BOX,
      Telephony.Mms.SUBJECT,
      Telephony.Mms.READ,
      Telephony.Mms.SUBSCRIPTION_ID,
    )
    runCatching {
      context.contentResolver.query(
        Telephony.Mms.CONTENT_URI,
        mmsProjection,
        "${Telephony.Mms.THREAD_ID} = ?",
        arrayOf(threadId.toString()),
        "${Telephony.Mms.DATE} DESC LIMIT ${limit / 2}",
      )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(Telephony.Mms._ID)
        val dateCol = cursor.getColumnIndexOrThrow(Telephony.Mms.DATE)
        val boxCol = cursor.getColumnIndexOrThrow(Telephony.Mms.MESSAGE_BOX)
        val subjCol = cursor.getColumnIndexOrThrow(Telephony.Mms.SUBJECT)
        val readCol = cursor.getColumnIndexOrThrow(Telephony.Mms.READ)
        val subCol = cursor.getColumnIndex(Telephony.Mms.SUBSCRIPTION_ID)

        while (cursor.moveToNext()) {
          val id = cursor.getLong(idCol)
          val rawDate = cursor.getLong(dateCol)
          val dateMs = if (rawDate < 10_000_000_000L) rawDate * 1000L else rawDate
          val box = cursor.getInt(boxCol)
          val subject = cursor.getString(subjCol).orEmpty()
          val isRead = cursor.getInt(readCol) != 0
          val subId = if (subCol >= 0) cursor.getInt(subCol) else -1

          val direction = if (box == Telephony.Mms.MESSAGE_BOX_INBOX) {
            MessageDirection.INCOMING
          } else {
            MessageDirection.OUTGOING
          }
          val status = when {
            direction == MessageDirection.INCOMING -> MessageStatus.RECEIVED
            box == Telephony.Mms.MESSAGE_BOX_OUTBOX -> MessageStatus.SENDING
            else -> MessageStatus.SENT
          }
          val (textBody, attachments) = loadMmsParts(id)
          val mmsAddr = queryMmsAddress(id, direction == MessageDirection.INCOMING).ifBlank { addressHint }

          messages += ChatMessage(
            messageKey = "mms_$id",
            providerId = id,
            threadId = threadId,
            address = mmsAddr,
            body = textBody,
            timestampMs = dateMs,
            direction = direction,
            status = status,
            isRead = isRead,
            isMms = true,
            subject = subject,
            subId = subId,
            simLabel = simRepository.simLabelForSubId(subId, sims),
            attachments = attachments,
          )
        }
      }
    }

    messages.sortBy { it.timestampMs }
    messages
  }

  private fun loadMmsParts(mmsId: Long): Pair<String, List<SmsAttachment>> {
    val textBuilder = StringBuilder()
    val attachments = ArrayList<SmsAttachment>()
    val partUri = Uri.parse("content://mms/part")
    val projection = arrayOf("_id", "ct", "text", "name", "fn")
    runCatching {
      context.contentResolver.query(
        partUri,
        projection,
        "mid = ?",
        arrayOf(mmsId.toString()),
        null,
      )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow("_id")
        val ctCol = cursor.getColumnIndexOrThrow("ct")
        val textCol = cursor.getColumnIndexOrThrow("text")
        val nameCol = cursor.getColumnIndex("name")
        val fnCol = cursor.getColumnIndex("fn")

        while (cursor.moveToNext()) {
          val partId = cursor.getLong(idCol)
          val mime = cursor.getString(ctCol).orEmpty()
          when {
            mime == "text/plain" -> {
              val partText = cursor.getString(textCol).orEmpty()
              if (partText.isNotEmpty()) {
                if (textBuilder.isNotEmpty()) textBuilder.append('\n')
                textBuilder.append(partText)
              }
            }
            mime != "application/smil" && mime.isNotBlank() -> {
              val fileName = listOfNotNull(
                if (fnCol >= 0) cursor.getString(fnCol) else null,
                if (nameCol >= 0) cursor.getString(nameCol) else null,
              ).firstOrNull { it.isNotBlank() }.orEmpty()
              attachments += SmsAttachment(
                id = partId,
                contentUri = "content://mms/part/$partId",
                mimeType = mime,
                fileName = fileName,
              )
            }
          }
        }
      }
    }
    return textBuilder.toString() to attachments
  }

  private fun queryMmsAddress(mmsId: Long, incoming: Boolean): String {
    val addrUri = Uri.parse("content://mms/$mmsId/addr")
    // 137 = FROM, 151 = TO in PduHeaders
    val targetType = if (incoming) 137 else 151
    var fallback = ""
    runCatching {
      context.contentResolver.query(
        addrUri,
        arrayOf("address", "type"),
        null,
        null,
        null,
      )?.use { cursor ->
        val addrCol = cursor.getColumnIndexOrThrow("address")
        val typeCol = cursor.getColumnIndexOrThrow("type")
        while (cursor.moveToNext()) {
          val addr = cursor.getString(addrCol).orEmpty()
          if (addr.isBlank() || addr == "insert-address-token") continue
          val type = cursor.getInt(typeCol)
          if (type == targetType) return addr
          if (fallback.isEmpty()) fallback = addr
        }
      }
    }
    return fallback
  }

  suspend fun sendSms(
    address: String,
    body: String,
    subId: Int = -1,
    deliveryReports: Boolean = settingsStore.settings.value.deliveryReportsEnabled,
  ): SendSmsResult = withContext(Dispatchers.IO) {
    if (!checkSendSmsPermission()) {
      return@withContext SendSmsResult.Error("SMS permission is required to send messages")
    }
    val cleanAddress = MessageUtils.normalizeAddress(address)
    if (!MessageUtils.isSendableAddress(cleanAddress)) {
      return@withContext SendSmsResult.Error("Enter a valid phone number")
    }
    val trimmedBody = body.trim()
    if (trimmedBody.isEmpty()) {
      return@withContext SendSmsResult.Error("Message cannot be empty")
    }

    val threadId = getOrCreateThreadId(cleanAddress)
    val effectiveSubId = if (subId >= 0) subId else settingsStore.settings.value.preferredSimSubId
    val smsManager = simRepository.resolveSmsManager(effectiveSubId)
    val isDefault = DeviceOptimizer.isDefaultSmsApp(context)

    // Only the default SMS app is responsible for writing sent messages to Telephony.Sms.
    val insertedUri: Uri? = if (isDefault) {
      runCatching {
        val values = ContentValues().apply {
          put(Telephony.Sms.ADDRESS, cleanAddress)
          put(Telephony.Sms.BODY, trimmedBody)
          put(Telephony.Sms.DATE, System.currentTimeMillis())
          put(Telephony.Sms.READ, 1)
          put(Telephony.Sms.SEEN, 1)
          put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
          if (threadId >= 0L) put(Telephony.Sms.THREAD_ID, threadId)
          if (effectiveSubId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, effectiveSubId)
          if (deliveryReports) put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_PENDING)
        }
        context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
      }.getOrNull()
    } else {
      null
    }

    val sendResult = runCatching {
      val parts = smsManager.divideMessage(trimmedBody)
      val requestCodeBase = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
      if (parts.size <= 1) {
        val sentPi = buildStatusPendingIntent(
          action = MessageActionReceiver.ACTION_SMS_SENT,
          smsUri = insertedUri,
          requestCode = requestCodeBase,
        )
        val deliveredPi = if (deliveryReports) {
          buildStatusPendingIntent(
            action = MessageActionReceiver.ACTION_SMS_DELIVERED,
            smsUri = insertedUri,
            requestCode = requestCodeBase + 1,
          )
        } else {
          null
        }
        smsManager.sendTextMessage(cleanAddress, null, trimmedBody, sentPi, deliveredPi)
      } else {
        val sentIntents = ArrayList<PendingIntent>(parts.size)
        val deliveryIntents = if (deliveryReports) ArrayList<PendingIntent>(parts.size) else null
        for (i in parts.indices) {
          sentIntents += buildStatusPendingIntent(
            action = MessageActionReceiver.ACTION_SMS_SENT,
            smsUri = insertedUri,
            requestCode = requestCodeBase + i * 2,
          )
          if (deliveryIntents != null) {
            deliveryIntents += buildStatusPendingIntent(
              action = MessageActionReceiver.ACTION_SMS_DELIVERED,
              smsUri = insertedUri,
              requestCode = requestCodeBase + i * 2 + 1,
            )
          }
        }
        smsManager.sendMultipartTextMessage(cleanAddress, null, parts, sentIntents, deliveryIntents)
      }
      true
    }

    return@withContext if (sendResult.isSuccess) {
      if (threadId >= 0L) {
        clearDraft(threadId)
      }
      refreshNow()
      SendSmsResult.Sent(threadId)
    } else {
      if (insertedUri != null) {
        runCatching {
          val failValues = ContentValues().apply {
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED)
          }
          context.contentResolver.update(insertedUri, failValues, null, null)
        }
      }
      SendSmsResult.Error(sendResult.exceptionOrNull()?.localizedMessage ?: "Unable to send SMS")
    }
  }

  private fun buildStatusPendingIntent(
    action: String,
    smsUri: Uri?,
    requestCode: Int,
  ): PendingIntent {
    val intent = Intent(context, MessageActionReceiver::class.java).apply {
      this.action = action
      if (smsUri != null) {
        putExtra(MessageActionReceiver.EXTRA_SMS_URI, smsUri.toString())
      }
    }
    return PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  suspend fun markThreadRead(threadId: Long): Boolean = withContext(Dispatchers.IO) {
    if (threadId < 0L || !DeviceOptimizer.isDefaultSmsApp(context)) return@withContext false
    val updated = runCatching {
      val values = ContentValues().apply {
        put(Telephony.Sms.READ, 1)
        put(Telephony.Sms.SEEN, 1)
      }
      val smsRows = context.contentResolver.update(
        Telephony.Sms.CONTENT_URI,
        values,
        "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
        arrayOf(threadId.toString()),
      )
      val mmsRows = context.contentResolver.update(
        Telephony.Mms.CONTENT_URI,
        values,
        "${Telephony.Mms.THREAD_ID} = ? AND ${Telephony.Mms.READ} = 0",
        arrayOf(threadId.toString()),
      )
      smsRows + mmsRows > 0
    }.getOrDefault(false)
    if (updated) refreshNow()
    updated
  }

  suspend fun markThreadUnread(threadId: Long): Boolean = withContext(Dispatchers.IO) {
    if (threadId < 0L || !DeviceOptimizer.isDefaultSmsApp(context)) return@withContext false
    val updated = runCatching {
      // Mark latest SMS in thread as unread
      var latestId = -1L
      context.contentResolver.query(
        Telephony.Sms.CONTENT_URI,
        arrayOf(Telephony.Sms._ID),
        "${Telephony.Sms.THREAD_ID} = ?",
        arrayOf(threadId.toString()),
        "${Telephony.Sms.DATE} DESC LIMIT 1",
      )?.use { cursor ->
        if (cursor.moveToFirst()) latestId = cursor.getLong(0)
      }
      if (latestId >= 0L) {
        val values = ContentValues().apply { put(Telephony.Sms.READ, 0) }
        context.contentResolver.update(
          ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, latestId),
          values,
          null,
          null,
        ) > 0
      } else {
        false
      }
    }.getOrDefault(false)
    if (updated) refreshNow()
    updated
  }

  suspend fun markAllRead(): Boolean = withContext(Dispatchers.IO) {
    if (!DeviceOptimizer.isDefaultSmsApp(context)) return@withContext false
    val ok = runCatching {
      val values = ContentValues().apply {
        put(Telephony.Sms.READ, 1)
        put(Telephony.Sms.SEEN, 1)
      }
      context.contentResolver.update(Telephony.Sms.CONTENT_URI, values, "${Telephony.Sms.READ} = 0", null)
      context.contentResolver.update(Telephony.Mms.CONTENT_URI, values, "${Telephony.Mms.READ} = 0", null)
      true
    }.getOrDefault(false)
    if (ok) refreshNow()
    ok
  }

  suspend fun deleteThread(threadId: Long): Boolean = withContext(Dispatchers.IO) {
    if (threadId < 0L || !DeviceOptimizer.isDefaultSmsApp(context)) return@withContext false
    val deleted = runCatching {
      val smsRows = context.contentResolver.delete(
        Telephony.Sms.CONTENT_URI,
        "${Telephony.Sms.THREAD_ID} = ?",
        arrayOf(threadId.toString()),
      )
      val mmsRows = context.contentResolver.delete(
        Telephony.Mms.CONTENT_URI,
        "${Telephony.Mms.THREAD_ID} = ?",
        arrayOf(threadId.toString()),
      )
      database.conversationMetaDao().deleteByThreadId(threadId)
      database.starredMessageDao().deleteByThread(threadId)
      smsRows + mmsRows > 0
    }.getOrDefault(false)
    if (deleted) refreshNow()
    deleted
  }

  suspend fun deleteMessage(messageKey: String): Boolean = withContext(Dispatchers.IO) {
    if (!DeviceOptimizer.isDefaultSmsApp(context)) return@withContext false
    val deleted = runCatching {
      when {
        messageKey.startsWith("sms_") -> {
          val id = messageKey.removePrefix("sms_").toLongOrNull() ?: return@runCatching false
          context.contentResolver.delete(
            ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id),
            null,
            null,
          ) > 0
        }
        messageKey.startsWith("mms_") -> {
          val id = messageKey.removePrefix("mms_").toLongOrNull() ?: return@runCatching false
          context.contentResolver.delete(
            ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, id),
            null,
            null,
          ) > 0
        }
        else -> false
      }
    }.getOrDefault(false)
    if (deleted) {
      database.starredMessageDao().deleteByKey(messageKey)
      refreshNow()
    }
    deleted
  }

  private suspend fun updateConversationMeta(
    threadId: Long,
    address: String,
    transform: (ConversationMetaEntity) -> ConversationMetaEntity,
  ) = withContext(Dispatchers.IO) {
    if (threadId < 0L) return@withContext
    val existing = database.conversationMetaDao().getByThreadId(threadId)
    val base = existing ?: ConversationMetaEntity(
      threadId = threadId,
      address = address,
      normalizedKey = MessageUtils.matchingKey(address),
    )
    database.conversationMetaDao().upsert(transform(base).copy(updatedAt = System.currentTimeMillis()))
  }

  suspend fun setPinned(threadId: Long, address: String, pinned: Boolean) =
    updateConversationMeta(threadId, address) { it.copy(isPinned = pinned) }

  suspend fun setArchived(threadId: Long, address: String, archived: Boolean) =
    updateConversationMeta(threadId, address) {
      it.copy(isArchived = archived, isPinned = if (archived) false else it.isPinned)
    }

  suspend fun setMuted(threadId: Long, address: String, muted: Boolean) =
    updateConversationMeta(threadId, address) { it.copy(isMuted = muted) }

  suspend fun setThreadPreferredSim(threadId: Long, address: String, subId: Int) =
    updateConversationMeta(threadId, address) { it.copy(preferredSubId = subId) }

  suspend fun saveDraft(threadId: Long, address: String, draft: String) =
    updateConversationMeta(threadId, address) { it.copy(draftText = draft) }

  suspend fun clearDraft(threadId: Long) = withContext(Dispatchers.IO) {
    val existing = database.conversationMetaDao().getByThreadId(threadId) ?: return@withContext
    if (existing.draftText.isNotEmpty()) {
      database.conversationMetaDao().upsert(existing.copy(draftText = "", updatedAt = System.currentTimeMillis()))
    }
  }

  suspend fun toggleStar(message: ChatMessage, displayName: String): Boolean = withContext(Dispatchers.IO) {
    val dao = database.starredMessageDao()
    val currentlyStarred = dao.isStarred(message.messageKey)
    if (currentlyStarred) {
      dao.deleteByKey(message.messageKey)
      false
    } else {
      dao.upsert(
        StarredMessageEntity(
          messageKey = message.messageKey,
          threadId = message.threadId,
          address = message.address,
          displayName = displayName,
          body = message.body.ifBlank { if (message.isMms) "MMS attachment" else "" },
          timestampMs = message.timestampMs,
          isIncoming = message.direction == MessageDirection.INCOMING,
        ),
      )
      true
    }
  }

  suspend fun searchMessages(query: String, limit: Int = 40): List<MessageSearchHit> = withContext(Dispatchers.IO) {
    val clean = query.trim()
    if (!checkReadSmsPermission() || clean.isEmpty()) return@withContext emptyList()
    val contactsMap = contactsRepository.contactsByMatchingKey()
    val hits = ArrayList<MessageSearchHit>()
    val pattern = "%$clean%"
    runCatching {
      context.contentResolver.query(
        Telephony.Sms.CONTENT_URI,
        arrayOf(
          Telephony.Sms._ID,
          Telephony.Sms.THREAD_ID,
          Telephony.Sms.ADDRESS,
          Telephony.Sms.BODY,
          Telephony.Sms.DATE,
        ),
        "${Telephony.Sms.BODY} LIKE ? OR ${Telephony.Sms.ADDRESS} LIKE ?",
        arrayOf(pattern, pattern),
        "${Telephony.Sms.DATE} DESC LIMIT $limit",
      )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
        val threadCol = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
        val addrCol = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
        val bodyCol = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
        val dateCol = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
        while (cursor.moveToNext()) {
          val id = cursor.getLong(idCol)
          val threadId = cursor.getLong(threadCol)
          val addr = cursor.getString(addrCol).orEmpty()
          val body = cursor.getString(bodyCol).orEmpty()
          val date = cursor.getLong(dateCol)
          val key = MessageUtils.matchingKey(addr)
          val contact = if (key.isNotEmpty()) contactsMap[key] else null
          val name = contact?.displayName?.takeIf { it.isNotBlank() }
            ?: MessageUtils.formatDisplayAddress(addr)
          hits += MessageSearchHit(
            messageKey = "sms_$id",
            threadId = threadId,
            address = addr,
            displayName = name,
            body = body,
            timestampMs = date,
          )
        }
      }
    }
    hits
  }

  private fun queryConversationHeads(): List<RawThreadHead> {
    if (!checkReadSmsPermission()) return emptyList()

    // Unread counts per thread
    val unreadByThread = HashMap<Long, Int>()
    runCatching {
      context.contentResolver.query(
        Telephony.Sms.CONTENT_URI,
        arrayOf(Telephony.Sms.THREAD_ID),
        "${Telephony.Sms.READ} = 0",
        null,
        null,
      )?.use { cursor ->
        while (cursor.moveToNext()) {
          val tid = cursor.getLong(0)
          unreadByThread[tid] = (unreadByThread[tid] ?: 0) + 1
        }
      }
    }
    runCatching {
      context.contentResolver.query(
        Telephony.Mms.CONTENT_URI,
        arrayOf(Telephony.Mms.THREAD_ID),
        "${Telephony.Mms.READ} = 0",
        null,
        null,
      )?.use { cursor ->
        while (cursor.moveToNext()) {
          val tid = cursor.getLong(0)
          unreadByThread[tid] = (unreadByThread[tid] ?: 0) + 1
        }
      }
    }

    // Latest SMS metadata per thread (provides exact body, address, incoming/outgoing, subId)
    val latestSmsByThread = HashMap<Long, LatestSmsMeta>()
    runCatching {
      context.contentResolver.query(
        Telephony.Sms.CONTENT_URI,
        arrayOf(
          Telephony.Sms.THREAD_ID,
          Telephony.Sms.ADDRESS,
          Telephony.Sms.BODY,
          Telephony.Sms.DATE,
          Telephony.Sms.TYPE,
          Telephony.Sms.SUBSCRIPTION_ID,
        ),
        null,
        null,
        "${Telephony.Sms.DATE} DESC LIMIT 2500",
      )?.use { cursor ->
        val tidCol = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
        val addrCol = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
        val bodyCol = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
        val dateCol = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
        val typeCol = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
        val subCol = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

        while (cursor.moveToNext()) {
          val tid = cursor.getLong(tidCol)
          if (!latestSmsByThread.containsKey(tid)) {
            latestSmsByThread[tid] = LatestSmsMeta(
              address = cursor.getString(addrCol).orEmpty(),
              body = cursor.getString(bodyCol).orEmpty(),
              timestampMs = cursor.getLong(dateCol),
              isIncoming = cursor.getInt(typeCol) == Telephony.Sms.MESSAGE_TYPE_INBOX,
              subId = if (subCol >= 0) cursor.getInt(subCol) else -1,
            )
          }
        }
      }
    }

    // Canonical address map for resolving recipient_ids in content://mms-sms/conversations?simple=true
    val canonicalMap = HashMap<Long, String>()
    runCatching {
      context.contentResolver.query(
        Uri.parse("content://mms-sms/canonical-addresses"),
        arrayOf("_id", "address"),
        null,
        null,
        null,
      )?.use { cursor ->
        while (cursor.moveToNext()) {
          canonicalMap[cursor.getLong(0)] = cursor.getString(1).orEmpty()
        }
      }
    }

    val threadsUri = Uri.parse("content://mms-sms/conversations?simple=true")
    val simpleResult = runCatching {
      val list = ArrayList<RawThreadHead>()
      context.contentResolver.query(
        threadsUri,
        arrayOf("_id", "date", "message_count", "recipient_ids", "snippet", "has_attachment"),
        null,
        null,
        "date DESC",
      )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow("_id")
        val dateCol = cursor.getColumnIndexOrThrow("date")
        val countCol = cursor.getColumnIndexOrThrow("message_count")
        val recCol = cursor.getColumnIndexOrThrow("recipient_ids")
        val snipCol = cursor.getColumnIndexOrThrow("snippet")
        val attCol = cursor.getColumnIndex("has_attachment")

        while (cursor.moveToNext()) {
          val tid = cursor.getLong(idCol)
          // Empty threads are kept here; buildConversations shows them only when they hold a draft.
          val msgCount = cursor.getInt(countCol)

          val rawDate = cursor.getLong(dateCol)
          val threadDateMs = if (rawDate in 1L..9_999_999_999L) rawDate * 1000L else rawDate
          val recIds = cursor.getString(recCol).orEmpty()
          val firstRecId = recIds.trim().split(' ').firstOrNull()?.toLongOrNull()
          val canonicalAddr = firstRecId?.let { canonicalMap[it] }.orEmpty()
          val latestSms = latestSmsByThread[tid]

          val addr = canonicalAddr.ifBlank { latestSms?.address.orEmpty() }
          if (addr.isBlank()) continue

          val threadSnippet = cursor.getString(snipCol).orEmpty()
          val snippet = if (latestSms != null && latestSms.timestampMs >= threadDateMs - 1000L) {
            latestSms.body
          } else {
            threadSnippet.ifBlank { latestSms?.body.orEmpty() }
          }
          val hasMms = if (attCol >= 0) cursor.getInt(attCol) != 0 else false

          list += RawThreadHead(
            threadId = tid,
            address = addr,
            snippet = snippet,
            timestampMs = maxOf(threadDateMs, latestSms?.timestampMs ?: 0L),
            unreadCount = unreadByThread[tid] ?: 0,
            messageCount = msgCount,
            isLatestIncoming = latestSms?.isIncoming ?: true,
            subId = latestSms?.subId ?: -1,
            hasMms = hasMms,
          )
        }
      }
      list
    }.getOrNull()

    if (simpleResult != null && simpleResult.any { it.messageCount > 0 }) {
      return simpleResult
    }

    // Fallback when simple=true is unavailable or reports no messages: group directly from
    // latestSmsByThread, keeping any empty threads so draft-only conversations still show.
    val emptyThreads = simpleResult.orEmpty().filter { it.threadId !in latestSmsByThread }
    return emptyThreads + latestSmsByThread.entries.map { (tid, sms) ->
      RawThreadHead(
        threadId = tid,
        address = sms.address,
        snippet = sms.body,
        timestampMs = sms.timestampMs,
        unreadCount = unreadByThread[tid] ?: 0,
        messageCount = 1,
        isLatestIncoming = sms.isIncoming,
        subId = sms.subId,
        hasMms = false,
      )
    }.sortedByDescending { it.timestampMs }
  }

  private data class RawThreadHead(
    val threadId: Long,
    val address: String,
    val snippet: String,
    val timestampMs: Long,
    val unreadCount: Int,
    val messageCount: Int,
    val isLatestIncoming: Boolean,
    val subId: Int,
    val hasMms: Boolean,
  )

  private data class LatestSmsMeta(
    val address: String,
    val body: String,
    val timestampMs: Long,
    val isIncoming: Boolean,
    val subId: Int,
  )
}
