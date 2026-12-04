package com.textora.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textora.app.data.local.SearchHistoryDao
import com.textora.app.data.local.SearchHistoryEntity
import com.textora.app.data.model.ContactSummary
import com.textora.app.data.model.ConversationSummary
import com.textora.app.data.model.MessageSearchHit
import com.textora.app.data.repository.ContactsRepository
import com.textora.app.data.repository.SmsMmsRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiState(
  val query: String = "",
  val recentQueries: List<String> = emptyList(),
  val matchingConversations: List<ConversationSummary> = emptyList(),
  val matchingContacts: List<ContactSummary> = emptyList(),
  val matchingMessages: List<MessageSearchHit> = emptyList(),
  /** True while message text is still being searched for the current query. */
  val isSearching: Boolean = false,
)

private data class MessageHits(val query: String, val hits: List<MessageSearchHit>)

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SearchViewModel(
  private val smsMmsRepository: SmsMmsRepository,
  private val contactsRepository: ContactsRepository,
  private val searchHistoryDao: SearchHistoryDao,
) : ViewModel() {

  private val query = MutableStateFlow("")

  private val messageHits = query
    .debounce(200L)
    .mapLatest { q ->
      val trimmed = q.trim()
      MessageHits(
        query = trimmed,
        hits = if (trimmed.length >= 2) smsMmsRepository.searchMessages(trimmed) else emptyList(),
      )
    }
    .onStart { emit(MessageHits(query = "", hits = emptyList())) }

  val uiState: StateFlow<SearchUiState> = combine(
    query,
    searchHistoryDao.observeRecent(),
    smsMmsRepository.conversations,
    contactsRepository.contacts,
    messageHits,
  ) { q, history, conversations, contacts, messageResult ->
    val trimmed = q.trim().lowercase()
    val searching = q.trim().length >= 2 && messageResult.query != q.trim()
    val convMatches = if (trimmed.isEmpty()) {
      emptyList()
    } else {
      conversations.filter { conv ->
        conv.displayName.lowercase().contains(trimmed) ||
          conv.address.lowercase().contains(trimmed) ||
          conv.snippet.lowercase().contains(trimmed)
      }.take(20)
    }
    val contactMatches = if (trimmed.isEmpty()) {
      emptyList()
    } else {
      contacts.filter { c ->
        c.displayName.lowercase().contains(trimmed) ||
          c.numbers.any { it.number.contains(trimmed) || it.normalizedNumber.contains(trimmed) }
      }.take(15)
    }

    SearchUiState(
      query = q,
      recentQueries = history.map { it.query },
      matchingConversations = convMatches,
      matchingContacts = contactMatches,
      matchingMessages = messageResult.hits,
      isSearching = searching,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = SearchUiState(),
  )

  fun onQueryChange(newQuery: String) {
    query.value = newQuery
  }

  fun submitSearch(explicitQuery: String = query.value) {
    val clean = explicitQuery.trim()
    if (clean.isEmpty()) return
    query.value = clean
    viewModelScope.launch {
      searchHistoryDao.upsert(SearchHistoryEntity(query = clean))
    }
  }

  fun deleteRecentQuery(q: String) {
    viewModelScope.launch {
      searchHistoryDao.delete(q)
    }
  }

  fun clearHistory() {
    viewModelScope.launch {
      searchHistoryDao.clearAll()
    }
  }
}
