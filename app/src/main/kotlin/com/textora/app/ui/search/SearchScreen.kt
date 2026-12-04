package com.textora.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textora.app.data.model.ContactSummary
import com.textora.app.data.model.ConversationSummary
import com.textora.app.data.model.MessageUtils
import com.textora.app.ui.components.AvatarBadge
import com.textora.app.ui.components.EmptyStateView

@Composable
fun SearchScreen(
  viewModel: SearchViewModel,
  onBack: () -> Unit,
  onOpenConversation: (ConversationSummary) -> Unit,
  onOpenContact: (ContactSummary) -> Unit,
  onOpenThreadHit: (threadId: Long, address: String, displayName: String) -> Unit,
  onStartDirectChat: (address: String, displayName: String) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val keyboardController = LocalSoftwareKeyboardController.current
  val focusManager = LocalFocusManager.current
  val focusRequester = remember { FocusRequester() }
  var autoFocusDone by rememberSaveable { mutableStateOf(false) }
  // The field keeps its own text so typing is never overwritten by the lagging search state.
  var queryText by rememberSaveable { mutableStateOf(uiState.query) }
  fun updateQuery(text: String) {
    queryText = text
    viewModel.onQueryChange(text)
  }

  LaunchedEffect(Unit) {
    // After the app is restored the field keeps its text while the search starts empty.
    if (queryText != viewModel.uiState.value.query) viewModel.onQueryChange(queryText)
    if (!autoFocusDone) {
      focusRequester.requestFocus()
      autoFocusDone = true
    }
  }

  fun dismissKeyboard() {
    keyboardController?.hide()
    focusManager.clearFocus()
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .navigationBarsPadding()
      .imePadding()
      .testTag("search_screen"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
    ) {
      IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
      }
      OutlinedTextField(
        value = queryText,
        onValueChange = ::updateQuery,
        placeholder = { Text("Search messages & contacts…") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
          if (queryText.isNotEmpty()) {
            IconButton(onClick = { updateQuery("") }) {
              Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
          onSearch = {
            dismissKeyboard()
            viewModel.submitSearch()
          },
        ),
        modifier = Modifier
          .weight(1f)
          .focusRequester(focusRequester)
          .testTag("search_input"),
      )
    }

    if (queryText.isBlank() && uiState.recentQueries.isEmpty()) {
      EmptyStateView(
        icon = Icons.Rounded.Search,
        title = "Search Messages",
        message = "Find conversations, contacts, phone numbers, or text inside any message.",
        modifier = Modifier.fillMaxSize(),
      )
    } else if (queryText.isBlank()) {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
      ) {
        item {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 4.dp),
          ) {
            Text(
              text = "Recent searches",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = viewModel::clearHistory) {
              Text("Clear")
            }
          }
        }
        items(uiState.recentQueries, key = { "sq_$it" }) { recent ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                dismissKeyboard()
                queryText = recent
                viewModel.submitSearch(recent)
              }
              .padding(horizontal = 16.dp, vertical = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.History,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              text = recent,
              style = MaterialTheme.typography.bodyLarge,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { viewModel.deleteRecentQuery(recent) }) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    } else {
      val sendableQuery = MessageUtils.isSendableAddress(queryText)
      // The results trail the field by a moment; until they catch up, the search is still running.
      val searchPending = uiState.isSearching || queryText.trim() != uiState.query.trim()
      val hasAnyMatches = uiState.matchingConversations.isNotEmpty() ||
        uiState.matchingContacts.isNotEmpty() ||
        uiState.matchingMessages.isNotEmpty()
      if (!sendableQuery && !hasAnyMatches) {
        // Message text is searched after a short pause; don't claim "no matches" before then.
        if (!searchPending) EmptyStateView(
          icon = Icons.Rounded.Search,
          title = "No matches found",
          message = "No messages or contacts match \"${queryText.trim()}\".",
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .testTag("search_results_list"),
          contentPadding = PaddingValues(bottom = 16.dp),
        ) {
          if (sendableQuery) {
            item(key = "direct_msg") {
              val formatted = MessageUtils.formatDisplayAddress(queryText)
              Surface(
                onClick = {
                  viewModel.submitSearch()
                  onStartDirectChat(MessageUtils.normalizeAddress(queryText), formatted)
                },
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 6.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  modifier = Modifier.padding(14.dp),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                  )
                  Text(
                    text = "Message $formatted",
                    style = MaterialTheme.typography.titleSmall,
                  )
                }
              }
            }
          }

          if (uiState.matchingConversations.isNotEmpty()) {
            item(key = "hdr_convs") {
              Text(
                text = "Conversations",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
              )
            }
            items(uiState.matchingConversations, key = { "scv_${it.threadId}_${it.address}" }) { conv ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    viewModel.submitSearch()
                    onOpenConversation(conv)
                  }
                  .padding(horizontal = 14.dp, vertical = 10.dp),
              ) {
                AvatarBadge(displayName = conv.displayName, photoUri = conv.photoUri, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = conv.displayName,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = conv.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }

          if (uiState.matchingContacts.isNotEmpty()) {
            item(key = "hdr_contacts") {
              Text(
                text = "Contacts",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
              )
            }
            items(uiState.matchingContacts, key = { "sc_${it.id}" }) { contact ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    viewModel.submitSearch()
                    onOpenContact(contact)
                  }
                  .padding(horizontal = 14.dp, vertical = 10.dp),
              ) {
                AvatarBadge(displayName = contact.displayName, photoUri = contact.photoUri, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = contact.displayName,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = MessageUtils.formatDisplayAddress(contact.primaryNumber),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }

          if (uiState.matchingMessages.isNotEmpty()) {
            item(key = "hdr_msgs") {
              Text(
                text = "Messages",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
              )
            }
            items(uiState.matchingMessages, key = { "sm_${it.messageKey}" }) { hit ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    viewModel.submitSearch()
                    onOpenThreadHit(hit.threadId, hit.address, hit.displayName)
                  }
                  .padding(horizontal = 14.dp, vertical = 10.dp),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.Chat,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "${hit.displayName} · ${MessageUtils.formatTimestamp(hit.timestampMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = hit.body,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
