package com.textora.app.ui.contacts

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textora.app.data.model.ContactSummary
import com.textora.app.data.model.ContactsFilter
import com.textora.app.data.model.MessageUtils
import com.textora.app.ui.components.AvatarBadge
import com.textora.app.ui.components.ContactFormDialog
import com.textora.app.ui.components.EmptyStateView
import com.textora.app.ui.components.PermissionSetupCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
  viewModel: ContactsViewModel,
  onMessageContact: (ContactSummary) -> Unit,
  onRequestPermissions: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var showAddDialog by remember { mutableStateOf(false) }
  // The field keeps its own text so typing is never overwritten by the lagging list state.
  var queryText by rememberSaveable { mutableStateOf(uiState.searchQuery) }
  fun updateQuery(text: String) {
    queryText = text
    viewModel.setSearchQuery(text)
  }
  LaunchedEffect(Unit) {
    // After the app is restored the field keeps its text while the filter starts empty.
    if (queryText != viewModel.uiState.value.searchQuery) viewModel.setSearchQuery(queryText)
  }

  Scaffold(
    contentWindowInsets = WindowInsets.statusBars,
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
        title = {
          Column {
            Text(
              text = "Contacts",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.testTag("contacts_title"),
            )
            Text(
              text = if (uiState.totalContacts == 1) "1 contact" else "${uiState.totalContacts} contacts",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(
            onClick = { showAddDialog = true },
            modifier = Modifier.testTag("contacts_add_btn"),
          ) {
            Icon(Icons.Rounded.PersonAdd, contentDescription = "Add contact")
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background)
        .imePadding(),
    ) {
      OutlinedTextField(
        value = queryText,
        onValueChange = ::updateQuery,
        placeholder = { Text("Search contacts…") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
          if (queryText.isNotEmpty()) {
            IconButton(onClick = { updateQuery("") }) {
              Icon(Icons.Rounded.Clear, contentDescription = "Clear")
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp)
          .testTag("contacts_search_input"),
      )

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp),
      ) {
        ContactsFilter.entries.forEach { filter ->
          FilterChip(
            selected = uiState.activeFilter == filter,
            onClick = { viewModel.setFilter(filter) },
            label = { Text(filter.label) },
            modifier = Modifier.testTag("contacts_filter_${filter.name.lowercase()}"),
          )
        }
      }

      if (!uiState.hasPermission) {
        PermissionSetupCard(
          title = "Contacts Permission Needed",
          message = "Allow Textora to display saved names and photos in your conversations.",
          actionLabel = "Grant Access",
          onAction = onRequestPermissions,
        )
      }

      PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.weight(1f),
      ) {
        if (uiState.items.isEmpty() && uiState.hasPermission && uiState.hasLoaded) {
          EmptyStateView(
            icon = Icons.Rounded.Contacts,
            title = if (uiState.searchQuery.isNotBlank()) "No matching contacts" else "No contacts found",
            message = if (uiState.searchQuery.isNotBlank()) {
              "Try a different name or phone number."
            } else {
              "Tap the add icon above to save a new contact."
            },
            modifier = Modifier.fillMaxSize().testTag("contacts_empty_state"),
          )
        } else if (uiState.items.isNotEmpty()) {
          LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("contacts_list"),
            contentPadding = PaddingValues(bottom = 16.dp),
          ) {
            items(uiState.items, key = { it.id }) { contact ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onMessageContact(contact) }
                  .padding(horizontal = 14.dp, vertical = 10.dp),
              ) {
                AvatarBadge(
                  displayName = contact.displayName,
                  photoUri = contact.photoUri,
                  size = 44.dp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = contact.displayName,
                      style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false),
                    )
                    if (contact.isStarred) {
                      Spacer(modifier = Modifier.width(6.dp))
                      Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Favorite",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }
                  Text(
                    text = MessageUtils.formatDisplayAddress(contact.primaryNumber),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(
                  onClick = {
                    val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", contact.primaryNumber, null))
                    runCatching { context.startActivity(intent) }
                  },
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Call ${contact.displayName}",
                    tint = MaterialTheme.colorScheme.secondary,
                  )
                }
                IconButton(onClick = { onMessageContact(contact) }) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Message,
                    contentDescription = "Message ${contact.displayName}",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showAddDialog) {
    ContactFormDialog(
      title = "New Contact",
      onDismiss = { showAddDialog = false },
      onSave = { name, number ->
        showAddDialog = false
        viewModel.createContact(name, number) { ok ->
          onShowMessage(if (ok) "Saved $name" else "Contacts write permission required")
        }
      },
    )
  }
}
