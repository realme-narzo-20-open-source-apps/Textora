package com.textora.app.core

import android.content.Context
import com.textora.app.data.local.AppDatabase
import com.textora.app.data.local.SettingsStore
import com.textora.app.data.repository.BlockedRepository
import com.textora.app.data.repository.ContactsRepository
import com.textora.app.data.repository.SimRepository
import com.textora.app.data.repository.SmsMmsRepository
import com.textora.app.messaging.MessageNotificationManager
import com.textora.app.messaging.ScheduledMessageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
  private val appContext = context.applicationContext
  val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  val database: AppDatabase = AppDatabase.create(appContext)
  val settingsStore: SettingsStore = SettingsStore(appContext)
  val deviceProfile: DeviceProfile = DeviceOptimizer.inspect(appContext)

  val simRepository: SimRepository = SimRepository(appContext)
  val contactsRepository: ContactsRepository = ContactsRepository(appContext, appScope)
  val blockedRepository: BlockedRepository = BlockedRepository(
    context = appContext,
    blockedSenderDao = database.blockedSenderDao(),
    blockedMessageLogDao = database.blockedMessageLogDao(),
  )
  val smsMmsRepository: SmsMmsRepository = SmsMmsRepository(
    context = appContext,
    database = database,
    contactsRepository = contactsRepository,
    blockedRepository = blockedRepository,
    simRepository = simRepository,
    settingsStore = settingsStore,
    scope = appScope,
    messagePageLimit = deviceProfile.messagePageLimit,
  )
  val notificationManager: MessageNotificationManager = MessageNotificationManager(appContext)
  val scheduledMessageManager: ScheduledMessageManager = ScheduledMessageManager(
    context = appContext,
    scheduledMessageDao = database.scheduledMessageDao(),
    smsMmsRepository = smsMmsRepository,
    notificationManager = notificationManager,
  )

  init {
    appScope.launch(Dispatchers.IO) {
      database.ensureDefaultQuickTemplates()
      scheduledMessageManager.rescheduleAllPending()
    }
    contactsRepository.refresh()
    smsMmsRepository.refresh()
  }
}
