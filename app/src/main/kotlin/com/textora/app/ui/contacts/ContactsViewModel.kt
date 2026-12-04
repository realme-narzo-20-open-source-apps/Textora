package com.textora.app.ui.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textora.app.data.model.ContactSummary
import com.textora.app.data.model.ContactsFilter
import com.textora.app.data.repository.ContactsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContactsUiState(
  val items: List<ContactSummary> = emptyList(),
  val totalContacts: Int = 0,
  val searchQuery: String = "",
  val activeFilter: ContactsFilter = ContactsFilter.ALL,
  val hasPermission: Boolean = false,
  val isRefreshing: Boolean = false,
  val hasLoaded: Boolean = false,
)

class ContactsViewModel(
  private val contactsRepository: ContactsRepository,
) : ViewModel() {

  private val searchQuery = MutableStateFlow("")
  private val activeFilter = MutableStateFlow(ContactsFilter.ALL)

  // Only a refresh the user asked for shows the pull-to-refresh spinner.
  private val userRefreshing = MutableStateFlow(false)

  private val loadState = combine(
    contactsRepository.hasReadPermission,
    contactsRepository.hasLoadedOnce,
    userRefreshing,
  ) { hasPerm, loaded, refreshing -> Triple(hasPerm, loaded, refreshing) }

  val uiState: StateFlow<ContactsUiState> = combine(
    contactsRepository.contacts,
    loadState,
    searchQuery,
    activeFilter,
  ) { contacts, (hasPerm, loaded, refreshing), query, filter ->
    val byFilter = when (filter) {
      ContactsFilter.ALL -> contacts
      ContactsFilter.FAVORITES -> contacts.filter { it.isStarred }
    }
    val q = query.trim().lowercase()
    val filtered = if (q.isEmpty()) {
      byFilter
    } else {
      byFilter.filter { c ->
        c.displayName.lowercase().contains(q) ||
          c.numbers.any { it.number.contains(q) || it.normalizedNumber.contains(q) }
      }
    }
    ContactsUiState(
      items = filtered,
      totalContacts = contacts.size,
      searchQuery = query,
      activeFilter = filter,
      hasPermission = hasPerm,
      isRefreshing = refreshing,
      hasLoaded = loaded,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = ContactsUiState(
      hasPermission = contactsRepository.checkReadPermission(),
      hasLoaded = contactsRepository.hasLoadedOnce.value,
    ),
  )

  fun setSearchQuery(query: String) {
    searchQuery.value = query
  }

  fun setFilter(filter: ContactsFilter) {
    activeFilter.value = filter
  }

  fun refresh() {
    val job = contactsRepository.refresh() ?: return
    userRefreshing.value = true
    viewModelScope.launch {
      try {
        job.join()
      } finally {
        userRefreshing.value = false
      }
    }
  }

  fun createContact(name: String, number: String, onDone: (Boolean) -> Unit) {
    viewModelScope.launch {
      val result = contactsRepository.createContact(name, number)
      onDone(result.isSuccess)
    }
  }
}
