package com.textora.app.ui.inbox

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textora.app.core.DeviceOptimizer
import com.textora.app.data.local.SettingsStore
import com.textora.app.data.model.ConversationSummary
import com.textora.app.data.model.InboxFilter
import com.textora.app.data.model.MessageCategory
import com.textora.app.data.repository.BlockedRepository
import com.textora.app.data.repository.SmsMmsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class InboxUiState(
  val items: List<ConversationSummary> = emptyList(),
  val totalUnreadCount: Int = 0,
  val totalConversationsCount: Int = 0,
  val activeFilter: InboxFilter = InboxFilter.ALL,
  val hasSmsPermission: Boolean = false,
  val isDefaultSmsApp: Boolean = false,
  val defaultSmsPromptDismissed: Boolean = false,
  val isRefreshing: Boolean = false,
  val hasLoaded: Boolean = false,
  val avatarMaxPx: Int = 192,
)

class InboxViewModel(
  private val appContext: Context,
  private val smsMmsRepository: SmsMmsRepository,
  private val blockedRepository: BlockedRepository,
  private val settingsStore: SettingsStore,
  private val avatarMaxPx: Int,
) : ViewModel() {

  private val activeFilter = MutableStateFlow(InboxFilter.ALL)
  private val defaultSmsState = MutableStateFlow(DeviceOptimizer.isDefaultSmsApp(appContext))

  // Only a refresh the user asked for shows the pull-to-refresh spinner; the automatic reloads
  // on resume and on every incoming message stay silent.
  private val userRefreshing = MutableStateFlow(false)

  private val loadState = combine(
    smsMmsRepository.hasSmsPermission,
    smsMmsRepository.hasLoadedOnce,
  ) { hasPerm, loaded -> hasPerm to loaded }

  val uiState: StateFlow<InboxUiState> = combine(
    smsMmsRepository.conversations,
    loadState,
    userRefreshing,
    activeFilter,
    settingsStore.settings,
  ) { allConversations, (hasPerm, loaded), refreshing, filter, settings ->
    val active = allConversations.filter { !it.isArchived && !it.isBlocked }
    val filtered = when (filter) {
      InboxFilter.ALL -> active
      InboxFilter.UNREAD -> active.filter { it.unreadCount > 0 }
      InboxFilter.PERSONAL -> active.filter { it.category == MessageCategory.PERSONAL }
      InboxFilter.OTP -> active.filter { it.category == MessageCategory.OTP || it.detectedOtp != null }
      InboxFilter.TRANSACTIONS -> active.filter { it.category == MessageCategory.TRANSACTIONS }
    }
    InboxUiState(
      items = filtered,
      totalUnreadCount = active.sumOf { it.unreadCount },
      totalConversationsCount = active.size,
      activeFilter = filter,
      hasSmsPermission = hasPerm,
      isDefaultSmsApp = defaultSmsState.value,
      defaultSmsPromptDismissed = settings.defaultSmsPromptDismissed,
      isRefreshing = refreshing,
      hasLoaded = loaded,
      avatarMaxPx = avatarMaxPx,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = InboxUiState(
      hasSmsPermission = smsMmsRepository.checkReadSmsPermission(),
      hasLoaded = smsMmsRepository.hasLoadedOnce.value,
      isDefaultSmsApp = defaultSmsState.value,
      avatarMaxPx = avatarMaxPx,
    ),
  )

  fun setFilter(filter: InboxFilter) {
    activeFilter.value = filter
  }

  fun refresh() {
    defaultSmsState.value = DeviceOptimizer.isDefaultSmsApp(appContext)
    val job = smsMmsRepository.refresh() ?: return
    userRefreshing.value = true
    viewModelScope.launch {
      try {
        job.join()
      } finally {
        userRefreshing.value = false
      }
    }
  }

  fun refreshDeviceStatus() {
    defaultSmsState.value = DeviceOptimizer.isDefaultSmsApp(appContext)
  }

  fun dismissDefaultSmsPrompt() {
    settingsStore.setDefaultSmsPromptDismissed(true)
  }

  fun togglePin(conv: ConversationSummary) {
    viewModelScope.launch {
      smsMmsRepository.setPinned(conv.threadId, conv.address, !conv.isPinned)
    }
  }

  fun archive(conv: ConversationSummary) {
    viewModelScope.launch {
      smsMmsRepository.setArchived(conv.threadId, conv.address, true)
    }
  }

  fun toggleMute(conv: ConversationSummary) {
    viewModelScope.launch {
      smsMmsRepository.setMuted(conv.threadId, conv.address, !conv.isMuted)
    }
  }

  fun toggleRead(conv: ConversationSummary, onNeedsDefault: () -> Unit) {
    viewModelScope.launch {
      val ok = if (conv.unreadCount > 0) {
        smsMmsRepository.markThreadRead(conv.threadId)
      } else {
        smsMmsRepository.markThreadUnread(conv.threadId)
      }
      if (!ok) onNeedsDefault()
    }
  }

  fun markAllRead(onNeedsDefault: () -> Unit) {
    viewModelScope.launch {
      if (!smsMmsRepository.markAllRead()) {
        onNeedsDefault()
      }
    }
  }

  fun blockSender(conv: ConversationSummary) {
    viewModelScope.launch {
      blockedRepository.blockSender(conv.address, conv.displayName)
    }
  }

  fun deleteThread(conv: ConversationSummary, onNeedsDefault: () -> Unit) {
    viewModelScope.launch {
      if (!smsMmsRepository.deleteThread(conv.threadId)) {
        onNeedsDefault()
      }
    }
  }
}
