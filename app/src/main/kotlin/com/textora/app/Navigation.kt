package com.textora.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.textora.app.core.AppContainer
import com.textora.app.data.model.ConversationSummary
import com.textora.app.data.model.MessageUtils
import com.textora.app.ui.archive.ArchiveScreen
import com.textora.app.ui.compose.NewConversationScreen
import com.textora.app.ui.contacts.ContactsScreen
import com.textora.app.ui.contacts.ContactsViewModel
import com.textora.app.ui.conversation.ConversationScreen
import com.textora.app.ui.conversation.ConversationViewModel
import com.textora.app.ui.inbox.InboxScreen
import com.textora.app.ui.inbox.InboxViewModel
import com.textora.app.ui.search.SearchScreen
import com.textora.app.ui.search.SearchViewModel
import com.textora.app.ui.settings.BlockedSendersScreen
import com.textora.app.ui.settings.SettingsScreen
import com.textora.app.ui.starred.StarredScreen
import kotlinx.coroutines.launch

data class PendingNavigation(
  val threadId: Long = -1L,
  val address: String = "",
  val displayName: String = "",
  val body: String = "",
)

private data class BottomTabItem(
  val key: NavKey,
  val label: String,
  val icon: ImageVector,
  val testTag: String,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextoraRoot(
  container: AppContainer,
  pendingNav: PendingNavigation?,
  onClearPendingNav: () -> Unit,
  onRequestPermissions: () -> Unit,
  onRequestDefaultSms: () -> Unit,
) {
  val context = LocalContext.current
  val backStack = rememberNavBackStack(InboxKey)
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  val inboxViewModel = remember(container) {
    InboxViewModel(
      appContext = context.applicationContext,
      smsMmsRepository = container.smsMmsRepository,
      blockedRepository = container.blockedRepository,
      settingsStore = container.settingsStore,
      avatarMaxPx = container.deviceProfile.avatarMaxPx,
    )
  }
  val contactsViewModel = remember(container) {
    ContactsViewModel(contactsRepository = container.contactsRepository)
  }
  val searchViewModel = remember(container) {
    SearchViewModel(
      smsMmsRepository = container.smsMmsRepository,
      contactsRepository = container.contactsRepository,
      searchHistoryDao = container.database.searchHistoryDao(),
    )
  }

  fun switchTopTab(tabKey: NavKey) {
    while (backStack.size > 1) {
      backStack.removeLastOrNull()
    }
    if (backStack.firstOrNull() != tabKey) {
      backStack[0] = tabKey
    }
  }

  fun goBack() {
    if (backStack.size > 1) backStack.removeLastOrNull()
  }

  fun openConversation(conv: ConversationSummary) {
    backStack.add(
      ConversationKey(
        threadId = conv.threadId,
        address = conv.address,
        displayName = conv.displayName,
      ),
    )
  }

  fun openChatByAddress(address: String, displayName: String, body: String = "") {
    val key = MessageUtils.matchingKey(address)
    val existing = container.smsMmsRepository.conversations.value.firstOrNull {
      MessageUtils.matchingKey(it.address) == key
    }
    backStack.add(
      ConversationKey(
        threadId = existing?.threadId ?: -1L,
        address = existing?.address ?: address,
        displayName = existing?.displayName ?: displayName,
        prefillBody = body,
      ),
    )
  }

  LaunchedEffect(pendingNav) {
    if (pendingNav != null) {
      switchTopTab(InboxKey)
      when {
        pendingNav.address.isNotBlank() -> {
          val resolvedTid = if (pendingNav.threadId >= 0L) {
            pendingNav.threadId
          } else {
            container.smsMmsRepository.conversations.value.firstOrNull {
              MessageUtils.addressesMatch(it.address, pendingNav.address)
            }?.threadId ?: -1L
          }
          val name = pendingNav.displayName.ifBlank {
            container.contactsRepository.findContactByAddress(pendingNav.address)?.displayName
              ?: MessageUtils.formatDisplayAddress(pendingNav.address)
          }
          backStack.add(
            ConversationKey(
              threadId = resolvedTid,
              address = pendingNav.address,
              displayName = name,
              prefillBody = pendingNav.body,
            ),
          )
        }
        pendingNav.body.isNotBlank() -> {
          backStack.add(NewConversationKey(prefillBody = pendingNav.body))
        }
      }
      onClearPendingNav()
    }
  }

  val tabs = remember {
    listOf(
      BottomTabItem(InboxKey, "Inbox", Icons.AutoMirrored.Rounded.Chat, "tab_inbox"),
      BottomTabItem(StarredKey, "Saved", Icons.Rounded.Star, "tab_starred"),
      BottomTabItem(ContactsKey, "Contacts", Icons.Rounded.Contacts, "tab_contacts"),
      BottomTabItem(ArchiveKey, "Archive", Icons.Rounded.Archive, "tab_archive"),
    )
  }

  val topKey = backStack.lastOrNull()
  val isRootTab = topKey == InboxKey || topKey == StarredKey || topKey == ContactsKey || topKey == ArchiveKey
  // While typing in a tab (Contacts search) the keyboard covers the tabs anyway; hiding them
  // lets the list end right above the keyboard.
  val imeVisible = WindowInsets.isImeVisible

  Column(modifier = Modifier.fillMaxSize()) {
    Box(modifier = Modifier.weight(1f)) {
      Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
      ) { _ ->
        NavDisplay(
          backStack = backStack,
          onBack = { goBack() },
          // Scopes each screen's ViewModels to its back stack entry, so a conversation's
          // ViewModel (and its message reload job) is cleared when the user leaves it.
          entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
          ),
          entryProvider = entryProvider {
            entry<InboxKey> {
              InboxScreen(
                viewModel = inboxViewModel,
                onOpenConversation = { openConversation(it) },
                onComposeNew = { backStack.add(NewConversationKey()) },
                onOpenSearch = { backStack.add(SearchKey) },
                onOpenSettings = { backStack.add(SettingsKey) },
                onRequestPermissions = onRequestPermissions,
                onRequestDefaultSms = onRequestDefaultSms,
              )
            }

            entry<StarredKey> {
              StarredScreen(
                container = container,
                onOpenThread = { tid, addr, name ->
                  backStack.add(ConversationKey(threadId = tid, address = addr, displayName = name))
                },
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              )
            }

            entry<ContactsKey> {
              ContactsScreen(
                viewModel = contactsViewModel,
                onMessageContact = { contact ->
                  openChatByAddress(contact.primaryNumber, contact.displayName)
                },
                onRequestPermissions = onRequestPermissions,
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              )
            }

            entry<ArchiveKey> {
              ArchiveScreen(
                container = container,
                onOpenConversation = { openConversation(it) },
                onOpenBlockedManager = { backStack.add(BlockedSendersKey) },
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              )
            }

            entry<SearchKey> {
              SearchScreen(
                viewModel = searchViewModel,
                onBack = { goBack() },
                onOpenConversation = { openConversation(it) },
                onOpenContact = { c -> openChatByAddress(c.primaryNumber, c.displayName) },
                onOpenThreadHit = { tid, addr, name ->
                  backStack.add(ConversationKey(threadId = tid, address = addr, displayName = name))
                },
                onStartDirectChat = { addr, name -> openChatByAddress(addr, name) },
              )
            }

            entry<NewConversationKey> { key ->
              NewConversationScreen(
                container = container,
                prefillAddress = key.prefillAddress,
                prefillBody = key.prefillBody,
                onBack = { goBack() },
                onStartChat = { addr, name, body ->
                  goBack()
                  openChatByAddress(addr, name, body)
                },
              )
            }

            entry<ConversationKey> { key ->
              val convVm = viewModel {
                ConversationViewModel(
                  container = container,
                  initialThreadId = key.threadId,
                  address = key.address,
                  fallbackDisplayName = key.displayName,
                  prefillBody = key.prefillBody,
                )
              }
              ConversationScreen(
                viewModel = convVm,
                onBack = { goBack() },
                onForwardMessage = { text ->
                  backStack.add(NewConversationKey(prefillBody = text))
                },
              )
            }

            entry<SettingsKey> {
              SettingsScreen(
                container = container,
                onOpenBlockedSenders = { backStack.add(BlockedSendersKey) },
                onRequestDefaultSms = onRequestDefaultSms,
                onBack = { goBack() },
              )
            }

            entry<BlockedSendersKey> {
              BlockedSendersScreen(
                blockedRepository = container.blockedRepository,
                settingsStore = container.settingsStore,
                onBack = { goBack() },
              )
            }
          },
        )
      }
    }

    if (isRootTab && !imeVisible) {
      NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        tabs.forEach { tab ->
          val selected = backStack.firstOrNull() == tab.key
          NavigationBarItem(
            selected = selected,
            onClick = { switchTopTab(tab.key) },
            icon = { Icon(tab.icon, contentDescription = tab.label) },
            label = { Text(tab.label) },
            modifier = Modifier.testTag(tab.testTag),
          )
        }
      }
    }
  }
}
