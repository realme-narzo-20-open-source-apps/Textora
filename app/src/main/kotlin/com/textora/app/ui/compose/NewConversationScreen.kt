package com.textora.app.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textora.app.core.AppContainer
import com.textora.app.data.model.MessageUtils
import com.textora.app.ui.components.AvatarBadge
import com.textora.app.ui.components.EmptyStateView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewConversationScreen(
  container: AppContainer,
  prefillAddress: String = "",
  prefillBody: String = "",
  onBack: () -> Unit,
  onStartChat: (address: String, displayName: String, body: String) -> Unit,
) {
  var query by remember(prefillAddress) { mutableStateOf(prefillAddress) }
  val contacts by container.contactsRepository.contacts.collectAsStateWithLifecycle()

  val filteredContacts = remember(contacts, query) {
    val q = query.trim().lowercase()
    if (q.isEmpty()) contacts
    else contacts.filter { c ->
      c.displayName.lowercase().contains(q) ||
        c.numbers.any { it.number.contains(q) || it.normalizedNumber.contains(q) }
    }
  }
  val canDirectMessage = MessageUtils.isSendableAddress(query)

  // Open with the keyboard up on the recipient field, as the user is here to type a recipient.
  val focusRequester = remember { FocusRequester() }
  var autoFocusDone by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    if (!autoFocusDone) {
      focusRequester.requestFocus()
      autoFocusDone = true
    }
  }

  Scaffold(
    modifier = Modifier.imePadding(),
    contentWindowInsets = WindowInsets.systemBars,
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
        title = {
          Text(
            text = "New Message",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.testTag("new_message_title"),
          )
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
    ) {
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Type name or phone number…") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(onClick = { query = "" }) {
              Icon(Icons.Rounded.Clear, contentDescription = "Clear")
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(
          onDone = {
            if (canDirectMessage) {
              val clean = MessageUtils.normalizeAddress(query)
              onStartChat(clean, MessageUtils.formatDisplayAddress(clean), prefillBody)
            }
          },
        ),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 6.dp)
          .focusRequester(focusRequester)
          .testTag("new_message_recipient_input"),
      )

      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 16.dp),
      ) {
        if (canDirectMessage) {
          item(key = "direct_send") {
            val clean = MessageUtils.normalizeAddress(query)
            val formatted = MessageUtils.formatDisplayAddress(clean)
            Surface(
              onClick = { onStartChat(clean, formatted, prefillBody) },
              color = MaterialTheme.colorScheme.surfaceVariant,
              contentColor = MaterialTheme.colorScheme.onSurface,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("new_message_direct_chip"),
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
                  text = "Send to $formatted",
                  style = MaterialTheme.typography.titleSmall,
                )
              }
            }
          }
        }

        if (filteredContacts.isEmpty() && !canDirectMessage) {
          item {
            EmptyStateView(
              icon = Icons.Rounded.Person,
              title = "Choose a recipient",
              message = "Enter any phone number above or select a contact.",
            )
          }
        } else {
          items(filteredContacts, key = { "nc_${it.id}" }) { contact ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clickable { onStartChat(contact.primaryNumber, contact.displayName, prefillBody) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
              AvatarBadge(
                displayName = contact.displayName,
                photoUri = contact.photoUri,
                size = 42.dp,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = contact.displayName,
                  style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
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
      }
    }
  }
}
