package com.textora.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.textora.app.data.local.AppDatabase
import com.textora.app.data.local.BlockedMessageLogEntity
import com.textora.app.data.local.BlockedSenderEntity
import com.textora.app.data.local.ConversationMetaEntity
import com.textora.app.data.local.QuickTemplateEntity
import com.textora.app.data.local.ScheduledMessageEntity
import com.textora.app.data.local.SearchHistoryEntity
import com.textora.app.data.local.StarredMessageEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {

  private lateinit var db: AppDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun blockedSendersAndLogs_persistAndDeleteCleanly() = runBlocking {
    val blockedDao = db.blockedSenderDao()
    val logDao = db.blockedMessageLogDao()

    blockedDao.upsert(BlockedSenderEntity("9876543210", "+91 98765 43210", "Promo"))
    assertTrue(blockedDao.isBlocked("9876543210"))

    logDao.insert(
      BlockedMessageLogEntity(
        address = "+91 98765 43210",
        normalizedKey = "9876543210",
        bodyPreview = "Exclusive offer",
      ),
    )
    assertEquals(1, logDao.observeAll().first().size)

    blockedDao.deleteByKey("9876543210")
    assertFalse(blockedDao.isBlocked("9876543210"))

    logDao.clearAll()
    assertTrue(logDao.observeAll().first().isEmpty())
  }

  @Test
  fun metadataStarredScheduledTemplatesAndSearchHistory_workEndToEnd() = runBlocking {
    db.ensureDefaultQuickTemplates()
    assertEquals(4, db.quickTemplateDao().count())
    val tplId = db.quickTemplateDao().upsert(QuickTemplateEntity(text = "Running 5 mins late", sortOrder = 4))
    assertEquals(5, db.quickTemplateDao().count())
    db.quickTemplateDao().deleteById(tplId)
    assertEquals(4, db.quickTemplateDao().count())

    val metaDao = db.conversationMetaDao()
    metaDao.upsert(
      ConversationMetaEntity(
        threadId = 42L,
        address = "+919876543210",
        normalizedKey = "9876543210",
        isPinned = true,
        draftText = "See you soon",
      ),
    )
    assertTrue(metaDao.getByThreadId(42L)?.isPinned == true)
    assertEquals("See you soon", metaDao.getByThreadId(42L)?.draftText)
    metaDao.deleteByThreadId(42L)
    assertNull(metaDao.getByThreadId(42L))

    val starDao = db.starredMessageDao()
    starDao.upsert(
      StarredMessageEntity(
        messageKey = "sms_101",
        threadId = 42L,
        address = "+919876543210",
        displayName = "Ankit",
        body = "Gate code is 4455",
        timestampMs = 1000L,
        isIncoming = true,
      ),
    )
    assertTrue(starDao.isStarred("sms_101"))
    starDao.deleteByKey("sms_101")
    assertFalse(starDao.isStarred("sms_101"))

    val schedDao = db.scheduledMessageDao()
    val schedId = schedDao.upsert(
      ScheduledMessageEntity(
        threadId = 42L,
        address = "+919876543210",
        displayName = "Ankit",
        body = "Good morning!",
        scheduledAtMs = System.currentTimeMillis() + 600_000L,
      ),
    )
    assertEquals(1, schedDao.getPending().size)
    schedDao.updateStatus(schedId, ScheduledMessageEntity.STATUS_CANCELLED)
    assertTrue(schedDao.getPending().isEmpty())
    schedDao.deleteById(schedId)

    val searchDao = db.searchHistoryDao()
    searchDao.upsert(SearchHistoryEntity("OTP"))
    assertEquals(1, searchDao.observeRecent().first().size)
    searchDao.clearAll()
    assertTrue(searchDao.observeRecent().first().isEmpty())
  }
}
