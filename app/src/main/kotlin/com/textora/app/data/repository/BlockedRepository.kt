package com.textora.app.data.repository

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import com.textora.app.data.local.BlockedMessageLogDao
import com.textora.app.data.local.BlockedMessageLogEntity
import com.textora.app.data.local.BlockedSenderDao
import com.textora.app.data.local.BlockedSenderEntity
import com.textora.app.data.model.MessageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class BlockedRepository(
  private val context: Context,
  private val blockedSenderDao: BlockedSenderDao,
  private val blockedMessageLogDao: BlockedMessageLogDao,
) {
  val blockedSenders: Flow<List<BlockedSenderEntity>> = blockedSenderDao.observeAll()
  val blockedLogs: Flow<List<BlockedMessageLogEntity>> = blockedMessageLogDao.observeAll()

  suspend fun blockSender(rawAddress: String, label: String = ""): Boolean = withContext(Dispatchers.IO) {
    val key = MessageUtils.matchingKey(rawAddress).ifEmpty { MessageUtils.normalizeAddress(rawAddress) }
    if (key.isEmpty()) return@withContext false

    blockedSenderDao.upsert(
      BlockedSenderEntity(
        normalizedKey = key,
        rawAddress = rawAddress.trim(),
        label = label.trim(),
      ),
    )

    if (!MessageUtils.isAlphanumericSender(rawAddress) && canSyncSystemBlockedNumbers()) {
      runCatching {
        val values = ContentValues().apply {
          put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, rawAddress.trim())
        }
        context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, values)
      }
    }
    true
  }

  suspend fun unblockSender(rawOrKey: String) = withContext(Dispatchers.IO) {
    val key = MessageUtils.matchingKey(rawOrKey).ifEmpty { MessageUtils.normalizeAddress(rawOrKey) }
    val all = blockedSenderDao.getAllOnce()
    val matching = all.filter {
      it.normalizedKey == rawOrKey ||
        it.normalizedKey == key ||
        MessageUtils.addressesMatch(it.rawAddress, rawOrKey)
    }
    for (item in matching) {
      blockedSenderDao.deleteByKey(item.normalizedKey)
      if (!MessageUtils.isAlphanumericSender(item.rawAddress) && canSyncSystemBlockedNumbers()) {
        runCatching {
          BlockedNumberContract.unblock(context, item.rawAddress)
        }
      }
    }
  }

  suspend fun isBlocked(rawAddress: String): Boolean = withContext(Dispatchers.IO) {
    val key = MessageUtils.matchingKey(rawAddress).ifEmpty { MessageUtils.normalizeAddress(rawAddress) }
    if (key.isEmpty()) return@withContext false
    if (blockedSenderDao.isBlocked(key)) return@withContext true
    if (!MessageUtils.isAlphanumericSender(rawAddress) && canSyncSystemBlockedNumbers()) {
      val systemBlocked = runCatching { BlockedNumberContract.isBlocked(context, rawAddress) }.getOrDefault(false)
      if (systemBlocked) return@withContext true
    }
    false
  }

  suspend fun logBlockedAttempt(address: String, body: String) = withContext(Dispatchers.IO) {
    val key = MessageUtils.matchingKey(address).ifEmpty { MessageUtils.normalizeAddress(address) }
    blockedMessageLogDao.insert(
      BlockedMessageLogEntity(
        address = address,
        normalizedKey = key,
        bodyPreview = body.take(160),
      ),
    )
  }

  suspend fun clearBlockedLog() = withContext(Dispatchers.IO) {
    blockedMessageLogDao.clearAll()
  }

  private fun canSyncSystemBlockedNumbers(): Boolean =
    runCatching { BlockedNumberContract.canCurrentUserBlockNumbers(context) }.getOrDefault(false)
}
