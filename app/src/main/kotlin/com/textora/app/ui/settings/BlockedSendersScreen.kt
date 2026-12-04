package com.textora.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textora.app.data.local.SettingsStore
import com.textora.app.data.model.MessageUtils
import com.textora.app.data.repository.BlockedRepository
import com.textora.app.ui.components.BlockSenderDialog
import com.textora.app.ui.components.EmptyStateView
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedSendersScreen(
  blockedRepository: BlockedRepository,
  settingsStore: SettingsStore,
  onBack: () -> Unit,
) {
  val blockedSenders by blockedRepository.blockedSenders.collectAsStateWithLifecycle(emptyList())
  val blockedLogs by blockedRepository.blockedLogs.collectAsStateWithLifecycle(emptyList())
  val settings by settingsStore.settings.collectAsStateWithLifecycle()
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  var showAddDialog by remember { mutableStateOf(false) }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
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
          Column {
            Text(
              text = "Blocked Senders",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.testTag("blocked_title"),
            )
            Text(
              text = "${blockedSenders.size} blocked",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(
            onClick = { showAddDialog = true },
            modifier = Modifier.testTag("blocked_add_btn"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = "Block sender")
          }
        },
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(bottom = 24.dp),
    ) {
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .testTag("blocked_switch_unknown")
            .fillMaxWidth()
            .toggleable(
              value = settings.blockUnknownSenders,
              role = Role.Switch,
              onValueChange = settingsStore::setBlockUnknownSenders,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = "Block Unknown Senders", style = MaterialTheme.typography.bodyLarge)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "Filter incoming phone numbers not saved in Contacts",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(checked = settings.blockUnknownSenders, onCheckedChange = null)
        }
        HorizontalDivider()
      }

      if (blockedSenders.isEmpty() && blockedLogs.isEmpty()) {
        item {
          EmptyStateView(
            icon = Icons.Rounded.Block,
            title = "No blocked senders",
            message = "Add phone numbers or sender IDs to filter unwanted messages.",
            actionLabel = "Add Sender",
            onAction = { showAddDialog = true },
          )
        }
      } else {
        if (blockedSenders.isNotEmpty()) {
          item {
            Text(
              text = "Blocked List",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
          }
          items(blockedSenders, key = { "bn_${it.normalizedKey}" }) { item ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = MessageUtils.formatDisplayAddress(item.rawAddress),
                  style = MaterialTheme.typography.bodyLarge,
                )
                val subtitle = buildList {
                  if (item.label.isNotBlank()) add(item.label)
                  add(MessageUtils.formatTimestamp(item.createdAt))
                }.joinToString(" · ")
                Text(
                  text = subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              TextButton(
                onClick = {
                  scope.launch {
                    blockedRepository.unblockSender(item.rawAddress)
                    snackbarHostState.showSnackbar("Unblocked ${item.rawAddress}")
                  }
                },
                modifier = Modifier.testTag("unblock_${item.normalizedKey}"),
              ) {
                Text("Unblock")
              }
            }
          }
        }

        if (blockedLogs.isNotEmpty()) {
          item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
              Text(
                text = "Blocked Message Log",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
              TextButton(onClick = { scope.launch { blockedRepository.clearBlockedLog() } }) {
                Text("Clear")
              }
            }
          }
          items(blockedLogs, key = { "bl_${it.id}" }) { log ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
              Icon(
                Icons.Rounded.Block,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = MessageUtils.formatDisplayAddress(log.address),
                  style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                  text = "${log.bodyPreview} · ${MessageUtils.formatTimestamp(log.receivedAt)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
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

  if (showAddDialog) {
    BlockSenderDialog(
      onDismiss = { showAddDialog = false },
      onBlock = { address, label ->
        showAddDialog = false
        scope.launch {
          blockedRepository.blockSender(address, label)
          snackbarHostState.showSnackbar("Blocked $address")
        }
      },
    )
  }
}
