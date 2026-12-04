package com.textora.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    ConversationMetaEntity::class,
    StarredMessageEntity::class,
    ScheduledMessageEntity::class,
    BlockedSenderEntity::class,
    BlockedMessageLogEntity::class,
    QuickTemplateEntity::class,
    SearchHistoryEntity::class,
  ],
  version = 1,
  exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun conversationMetaDao(): ConversationMetaDao
  abstract fun starredMessageDao(): StarredMessageDao
  abstract fun scheduledMessageDao(): ScheduledMessageDao
  abstract fun blockedSenderDao(): BlockedSenderDao
  abstract fun blockedMessageLogDao(): BlockedMessageLogDao
  abstract fun quickTemplateDao(): QuickTemplateDao
  abstract fun searchHistoryDao(): SearchHistoryDao

  suspend fun ensureDefaultQuickTemplates() {
    val dao = quickTemplateDao()
    if (dao.count() == 0) {
      dao.insertAll(DEFAULT_TEMPLATES)
    }
  }

  companion object {
    val DEFAULT_TEMPLATES = listOf(
      QuickTemplateEntity(text = "On my way!", sortOrder = 0),
      QuickTemplateEntity(text = "I'll call you right back.", sortOrder = 1),
      QuickTemplateEntity(text = "In a meeting, talk soon.", sortOrder = 2),
      QuickTemplateEntity(text = "Reached safely.", sortOrder = 3),
    )

    fun create(context: Context): AppDatabase {
      return Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        "textora.db",
      )
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
    }
  }
}
