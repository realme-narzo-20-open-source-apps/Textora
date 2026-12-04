package com.textora.app.ui.conversation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textora.app.core.AppContainer
import com.textora.app.data.local.QuickTemplateEntity
import com.textora.app.data.local.ScheduledMessageEntity
import com.textora.app.data.model.ChatMessage
import com.textora.app.data.model.MessageDirection
import com.textora.app.data.model.MessageUtils
import com.textora.app.data.model.OtpExtractor
import com.textora.app.data.model.SimAccountInfo
import com.textora.app.data.repository.SendSmsResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ConversationUiState(
  val threadId: Long = -1L,
  val address: String = "",
  val displayName: String = "",
  val photoUri: String? = null,
  val messages: List<ChatMessage> = emptyList(),
  val scheduledForThread: List<ScheduledMessageEntity> = emptyList(),
  val quickTemplates: List<QuickTemplateEntity> = emptyList(),
  val showCharacterCount: Boolean = true,
  val enterKeySends: Boolean = false,
  val canReply: Boolean = true,
  val latestOtp: String? = null,
  val isPinned: Boolean = false,
  val isArchived: Boolean = false,
  val isMuted: Boolean = false,
  val isBlocked: Boolean = false,
  val sims: List<SimAccountInfo> = emptyList(),
  val selectedSubId: Int = -1,
  val attachmentMaxPx: Int = 720,
  val isSending: Boolean = false,
  val hasLoadedOnce: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationViewModel(
  private val container: AppContainer,
  initialThreadId: Long,
  val address: String,
  fallbackDisplayName: String,
  prefillBody: String = "",
) : ViewModel() {

  private val resolvedThreadId = MutableStateFlow(initialThreadId)
  private val rawMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
  private val draftText = MutableStateFlow(prefillBody)

  /**
   * The composer text, updated synchronously. The text field owns its cursor and only follows this
   * when the draft changes elsewhere (restored from storage, cleared after sending or scheduling);
   * binding the field to [uiState] instead lags a frame behind typing.
   */
  val draft: StateFlow<String> = draftText.asStateFlow()
  private val isSending = MutableStateFlow(false)
  private val hasLoadedOnce = MutableStateFlow(false)
  private val selectedSubIdOverride = MutableStateFlow<Int?>(null)

  private val threadMetaFlow = resolvedThreadId.flatMapLatest { tid ->
    if (tid >= 0L) {
      container.database.conversationMetaDao().observeAll()
    } else {
      flowOf(emptyList())
    }
  }

  private data class DbBundle(
    val starred: List<com.textora.app.data.local.StarredMessageEntity>,
    val scheduled: List<ScheduledMessageEntity>,
    val templates: List<QuickTemplateEntity>,
    val metas: List<com.textora.app.data.local.ConversationMetaEntity>,
    val blocked: List<com.textora.app.data.local.BlockedSenderEntity>,
  )

  private data class LocalInputBundle(
    val sending: Boolean,
    val loaded: Boolean,
    val subOverride: Int?,
  )

  private val dbBundleFlow = combine(
    container.database.starredMessageDao().observeAll(),
    container.database.scheduledMessageDao().observeAll(),
    container.database.quickTemplateDao().observeAll(),
    threadMetaFlow,
    container.blockedRepository.blockedSenders,
  ) { starred, scheduled, templates, metas, blocked ->
    DbBundle(starred, scheduled, templates, metas, blocked)
  }

  // The draft is deliberately not part of this state: rebuilding it on every keystroke would
  // re-map all messages and re-query the SIM list while the user types. See [draft].
  private val localInputFlow = combine(
    isSending,
    hasLoadedOnce,
    selectedSubIdOverride,
  ) { sending, loaded, subOverride ->
    LocalInputBundle(sending, loaded, subOverride)
  }

  private val contentBundleFlow = combine(
    resolvedThreadId,
    rawMessages,
    dbBundleFlow,
    container.contactsRepository.contacts,
    container.settingsStore.settings,
  ) { tid, msgs, db, _, settings ->
    Triple(tid, msgs, db) to settings
  }

  val uiState: StateFlow<ConversationUiState> = combine(
    contentBundleFlow,
    localInputFlow,
  ) { (core, settings), local ->
    val (tid, msgs, db) = core
    val starred = db.starred
    val scheduled = db.scheduled
    val templates = db.templates
    val metas = db.metas
    val blocked = db.blocked
    val sending = local.sending
    val loaded = local.loaded
    val subOverride = local.subOverride

    val starredKeys = starred.map { it.messageKey }.toHashSet()
    val enrichedMsgs = msgs.map { it.copy(isStarred = starredKeys.contains(it.messageKey)) }
    val meta = metas.firstOrNull { it.threadId == tid }
    val contact = container.contactsRepository.findContactByAddress(address)
    val displayName = contact?.displayName?.takeIf { it.isNotBlank() }
      ?: fallbackDisplayName.ifBlank { MessageUtils.formatDisplayAddress(address) }

    val addrKey = MessageUtils.matchingKey(address)
    val isBlocked = blocked.any { it.normalizedKey == addrKey }
    val threadScheduled = scheduled.filter {
      it.status == ScheduledMessageEntity.STATUS_PENDING &&
        MessageUtils.addressesMatch(it.address, address)
    }

    val latestIncoming = enrichedMsgs.lastOrNull { it.direction == MessageDirection.INCOMING }
    val latestOtp = if (settings.otpDetectionEnabled && latestIncoming != null) {
      OtpExtractor.extractOtp(latestIncoming.body)
    } else {
      null
    }

    val sims = container.simRepository.getActiveSims()
    val effectiveSubId = subOverride
      ?: meta?.preferredSubId?.takeIf { it >= 0 }
      ?: settings.preferredSimSubId.takeIf { it >= 0 }
      ?: sims.firstOrNull()?.subscriptionId
      ?: -1

    ConversationUiState(
      threadId = tid,
      address = address,
      displayName = displayName,
      photoUri = contact?.photoUri,
      messages = enrichedMsgs,
      scheduledForThread = threadScheduled,
      quickTemplates = templates,
      showCharacterCount = settings.showCharacterCount,
      enterKeySends = settings.enterKeySendsMessage,
      canReply = MessageUtils.isSendableAddress(address),
      latestOtp = latestOtp,
      isPinned = meta?.isPinned ?: false,
      isArchived = meta?.isArchived ?: false,
      isMuted = meta?.isMuted ?: false,
      isBlocked = isBlocked,
      sims = sims,
      selectedSubId = effectiveSubId,
      attachmentMaxPx = container.deviceProfile.attachmentMaxPx,
      isSending = sending,
      hasLoadedOnce = loaded,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = ConversationUiState(
      threadId = initialThreadId,
      address = address,
      displayName = fallbackDisplayName.ifBlank { MessageUtils.formatDisplayAddress(address) },
      canReply = MessageUtils.isSendableAddress(address),
    ),
  )

  init {
    viewModelScope.launch {
      if (resolvedThreadId.value < 0L && address.isNotBlank()) {
        val tid = container.smsMmsRepository.getOrCreateThreadId(address)
        if (tid >= 0L) resolvedThreadId.value = tid
      }
      val tid = resolvedThreadId.value
      if (tid >= 0L) {
        container.notificationManager.cancelThreadNotification(tid, address)
        container.smsMmsRepository.markThreadRead(tid)
        if (prefillBody.isEmpty()) {
          val savedDraft = container.database.conversationMetaDao().getByThreadId(tid)?.draftText.orEmpty()
          if (savedDraft.isNotEmpty()) draftText.value = savedDraft
        }
      }
      loadMessages()
    }

    viewModelScope.launch {
      container.smsMmsRepository.providerRevision.collect {
        if (resolvedThreadId.value >= 0L) {
          loadMessages()
        }
      }
    }
  }

  private suspend fun loadMessages() {
    val tid = resolvedThreadId.value
    if (tid >= 0L) {
      rawMessages.value = container.smsMmsRepository.loadMessagesForThread(tid, address)
    }
    hasLoadedOnce.value = true
  }

  fun onDraftChange(text: String) {
    draftText.value = text
    val tid = resolvedThreadId.value
    if (tid >= 0L) {
      viewModelScope.launch {
        container.smsMmsRepository.saveDraft(tid, address, text)
      }
    }
  }

  fun selectSim(subId: Int) {
    selectedSubIdOverride.value = subId
    val tid = resolvedThreadId.value
    if (tid >= 0L) {
      viewModelScope.launch {
        container.smsMmsRepository.setThreadPreferredSim(tid, address, subId)
      }
    }
  }

  fun sendMessage(onResult: (String?) -> Unit) {
    val body = draftText.value.trim()
    if (body.isEmpty() || isSending.value) return
    val currentState = uiState.value
    isSending.value = true
    viewModelScope.launch {
      try {
        when (val result = container.smsMmsRepository.sendSms(address, body, currentState.selectedSubId)) {
          is SendSmsResult.Sent -> {
            draftText.value = ""
            if (result.threadId >= 0L && resolvedThreadId.value != result.threadId) {
              resolvedThreadId.value = result.threadId
            }
            loadMessages()
            onResult(null)
          }
          is SendSmsResult.Error -> {
            onResult(result.message)
          }
        }
      } finally {
        isSending.value = false
      }
    }
  }

  fun scheduleMessage(scheduledAtMs: Long, onScheduled: () -> Unit) {
    val body = draftText.value.trim()
    if (body.isEmpty()) return
    val state = uiState.value
    viewModelScope.launch {
      val tid = if (resolvedThreadId.value >= 0L) {
        resolvedThreadId.value
      } else {
        container.smsMmsRepository.getOrCreateThreadId(address).also {
          if (it >= 0L) resolvedThreadId.value = it
        }
      }
      container.scheduledMessageManager.schedule(
        threadId = tid,
        address = address,
        displayName = state.displayName,
        body = body,
        subId = state.selectedSubId,
        scheduledAtMs = scheduledAtMs,
      )
      draftText.value = ""
      if (tid >= 0L) container.smsMmsRepository.clearDraft(tid)
      onScheduled()
    }
  }

  fun cancelScheduled(id: Long) {
    viewModelScope.launch {
      container.scheduledMessageManager.cancel(id)
    }
  }

  fun toggleStar(message: ChatMessage) {
    viewModelScope.launch {
      container.smsMmsRepository.toggleStar(message, uiState.value.displayName)
    }
  }

  fun deleteMessage(message: ChatMessage, onNeedsDefault: () -> Unit) {
    viewModelScope.launch {
      if (!container.smsMmsRepository.deleteMessage(message.messageKey)) {
        onNeedsDefault()
      } else {
        loadMessages()
      }
    }
  }

  fun togglePin() {
    val tid = resolvedThreadId.value
    if (tid < 0L) return
    viewModelScope.launch {
      container.smsMmsRepository.setPinned(tid, address, !uiState.value.isPinned)
    }
  }

  fun toggleArchive() {
    val tid = resolvedThreadId.value
    if (tid < 0L) return
    viewModelScope.launch {
      container.smsMmsRepository.setArchived(tid, address, !uiState.value.isArchived)
    }
  }

  fun toggleMute() {
    val tid = resolvedThreadId.value
    if (tid < 0L) return
    viewModelScope.launch {
      container.smsMmsRepository.setMuted(tid, address, !uiState.value.isMuted)
    }
  }

  fun toggleBlock() {
    viewModelScope.launch {
      if (uiState.value.isBlocked) {
        container.blockedRepository.unblockSender(address)
      } else {
        container.blockedRepository.blockSender(address, uiState.value.displayName)
      }
    }
  }

  fun deleteThread(onDeleted: () -> Unit, onNeedsDefault: () -> Unit) {
    val tid = resolvedThreadId.value
    if (tid < 0L) return
    viewModelScope.launch {
      if (container.smsMmsRepository.deleteThread(tid)) {
        onDeleted()
      } else {
        onNeedsDefault()
      }
    }
  }
}
