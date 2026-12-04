package com.textora.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationMetaDao {
  @Query("SELECT * FROM conversation_meta")
  fun observeAll(): Flow<List<ConversationMetaEntity>>

  @Query("SELECT * FROM conversation_meta WHERE threadId = :threadId LIMIT 1")
  suspend fun getByThreadId(threadId: Long): ConversationMetaEntity?

  @Query("SELECT * FROM conversation_meta WHERE normalizedKey = :key LIMIT 1")
  suspend fun getByKey(key: String): ConversationMetaEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(meta: ConversationMetaEntity)

  @Query("DELETE FROM conversation_meta WHERE threadId = :threadId")
  suspend fun deleteByThreadId(threadId: Long)
}

@Dao
interface StarredMessageDao {
  @Query("SELECT * FROM starred_messages ORDER BY starredAt DESC")
  fun observeAll(): Flow<List<StarredMessageEntity>>

  @Query("SELECT EXISTS(SELECT 1 FROM starred_messages WHERE messageKey = :messageKey)")
  suspend fun isStarred(messageKey: String): Boolean

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: StarredMessageEntity)

  @Query("DELETE FROM starred_messages WHERE messageKey = :messageKey")
  suspend fun deleteByKey(messageKey: String)

  @Query("DELETE FROM starred_messages WHERE threadId = :threadId")
  suspend fun deleteByThread(threadId: Long)
}

@Dao
interface ScheduledMessageDao {
  @Query("SELECT * FROM scheduled_messages ORDER BY scheduledAtMs ASC")
  fun observeAll(): Flow<List<ScheduledMessageEntity>>

  @Query("SELECT * FROM scheduled_messages WHERE status = 'PENDING' ORDER BY scheduledAtMs ASC")
  suspend fun getPending(): List<ScheduledMessageEntity>

  @Query("SELECT * FROM scheduled_messages WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): ScheduledMessageEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: ScheduledMessageEntity): Long

  @Query("UPDATE scheduled_messages SET status = :status WHERE id = :id")
  suspend fun updateStatus(id: Long, status: String)

  @Query("DELETE FROM scheduled_messages WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface BlockedSenderDao {
  @Query("SELECT * FROM blocked_senders ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<BlockedSenderEntity>>

  @Query("SELECT * FROM blocked_senders")
  suspend fun getAllOnce(): List<BlockedSenderEntity>

  @Query("SELECT EXISTS(SELECT 1 FROM blocked_senders WHERE normalizedKey = :normalizedKey)")
  suspend fun isBlocked(normalizedKey: String): Boolean

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: BlockedSenderEntity)

  @Query("DELETE FROM blocked_senders WHERE normalizedKey = :normalizedKey")
  suspend fun deleteByKey(normalizedKey: String)
}

@Dao
interface BlockedMessageLogDao {
  @Query("SELECT * FROM blocked_message_logs ORDER BY receivedAt DESC LIMIT 100")
  fun observeAll(): Flow<List<BlockedMessageLogEntity>>

  @Insert
  suspend fun insert(entry: BlockedMessageLogEntity)

  @Query("DELETE FROM blocked_message_logs")
  suspend fun clearAll()
}

@Dao
interface QuickTemplateDao {
  @Query("SELECT * FROM quick_templates ORDER BY sortOrder ASC, id ASC")
  fun observeAll(): Flow<List<QuickTemplateEntity>>

  @Query("SELECT COUNT(*) FROM quick_templates")
  suspend fun count(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(items: List<QuickTemplateEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: QuickTemplateEntity): Long

  @Query("DELETE FROM quick_templates WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface SearchHistoryDao {
  @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT 15")
  fun observeRecent(): Flow<List<SearchHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: SearchHistoryEntity)

  @Query("DELETE FROM search_history WHERE `query` = :query")
  suspend fun delete(query: String)

  @Query("DELETE FROM search_history")
  suspend fun clearAll()
}
