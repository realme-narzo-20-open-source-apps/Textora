package com.textora.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversation_meta")
data class ConversationMetaEntity(
  @PrimaryKey val threadId: Long,
  val address: String,
  val normalizedKey: String,
  val isPinned: Boolean = false,
  val isArchived: Boolean = false,
  val isMuted: Boolean = false,
  val preferredSubId: Int = -1,
  val draftText: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "starred_messages")
data class StarredMessageEntity(
  @PrimaryKey val messageKey: String,
  val threadId: Long,
  val address: String,
  val displayName: String,
  val body: String,
  val timestampMs: Long,
  val isIncoming: Boolean,
  val starredAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "scheduled_messages")
data class ScheduledMessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val threadId: Long,
  val address: String,
  val displayName: String,
  val body: String,
  val subId: Int = -1,
  val scheduledAtMs: Long,
  val status: String = STATUS_PENDING,
  val createdAtMs: Long = System.currentTimeMillis(),
) {
  companion object {
    const val STATUS_PENDING = "PENDING"
    const val STATUS_SENT = "SENT"
    const val STATUS_FAILED = "FAILED"
    const val STATUS_CANCELLED = "CANCELLED"
  }
}

@Entity(tableName = "blocked_senders")
data class BlockedSenderEntity(
  @PrimaryKey val normalizedKey: String,
  val rawAddress: String,
  val label: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "blocked_message_logs")
data class BlockedMessageLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val address: String,
  val normalizedKey: String,
  val bodyPreview: String,
  val receivedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "quick_templates")
data class QuickTemplateEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val text: String,
  val sortOrder: Int = 0,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
  @PrimaryKey val query: String,
  val timestamp: Long = System.currentTimeMillis(),
)
