package com.textora.app.ui.archive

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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textora.app.core.AppContainer
import com.textora.app.data.model.ConversationSummary
import com.textora.app.data.model.MessageUtils
import com.textora.app.ui.components.AvatarBadge
import com.textora.app.ui.components.EmptyStateView
import kotlinx.coroutines.launch

private enum class ArchiveFilter(val label: String) {
  ARCHIVED("Archived"),
  BLOCKED("Blocked"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(
  container: AppContainer,
  onOpenConversation: (ConversationSummary) -> Unit,
  onOpenBlockedManager: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val scope = rememberCoroutineScope()
  val conversations by container.smsMmsRepository.conversations.collectAsStateWithLifecycle()
  val blockedSenders by container.blockedRepository.blockedSenders.collectAsStateWithLifecycle(emptyList())

  val archived = remember(conversations) { conversations.filter { it.isArchived && !it.isBlocked } }
  val blockedThreads = remember(conversations) { conversations.filter { it.isBlocked } }
  var selectedTab by remember { mutableStateOf(ArchiveFilter.ARCHIVED) }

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
              text = "Archive",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.testTag("archive_title"),
            )
            Text(
              text = "${archived.size} archived · ${blockedSenders.size} blocked",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(
            onClick = onOpenBlockedManager,
            modifier = Modifier.testTag("archive_manage_blocked_btn"),
          ) {
            Icon(Icons.Rounded.PersonOff, contentDescription = "Manage blocked senders")
          }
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
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp),
      ) {
        ArchiveFilter.entries.forEach { filter ->
          FilterChip(
            selected = selectedTab == filter,
            onClick = { selectedTab = filter },
            label = { Text(filter.label) },
            modifier = Modifier.testTag("archive_filter_${filter.name.lowercase()}"),
          )
        }
      }

      if (selectedTab == ArchiveFilter.ARCHIVED) {
        if (archived.isEmpty()) {
          EmptyStateView(
            icon = Icons.Rounded.Archive,
            title = "No archived chats",
            message = "Long-press a conversation in Inbox to archive it without deleting messages.",
            modifier = Modifier.weight(1f).testTag("archive_empty_state"),
          )
        } else {
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp),
          ) {
            items(archived, key = { "arch_${it.threadId}" }) { conv ->
              ArchiveConversationRow(conversation = conv, onClick = { onOpenConversation(conv) }) {
                IconButton(
                  onClick = {
                    scope.launch {
                      container.smsMmsRepository.setArchived(conv.threadId, conv.address, false)
                      onShowMessage("Unarchived ${conv.displayName}")
                    }
                  },
                ) {
                  Icon(Icons.Rounded.Unarchive, contentDescription = "Unarchive")
                }
              }
            }
          }
        }
      } else {
        if (blockedThreads.isEmpty() && blockedSenders.isEmpty()) {
          EmptyStateView(
            icon = Icons.Rounded.Block,
            title = "No blocked messages",
            message = "Blocked numbers and sender IDs stay out of your main inbox.",
            actionLabel = "Manage Blocklist",
            onAction = onOpenBlockedManager,
            modifier = Modifier.weight(1f).testTag("blocked_tab_empty_state"),
          )
        } else {
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp),
          ) {
            // Blocked conversations are hidden from Inbox and Archived; this is where their
            // messages can still be read.
            if (blockedThreads.isNotEmpty()) {
              item(key = "hdr_blocked_threads") { ListSectionLabel("Conversations") }
              items(blockedThreads, key = { "blkt_${it.threadId}" }) { conv ->
                ArchiveConversationRow(conversation = conv, onClick = { onOpenConversation(conv) })
              }
              item(key = "hdr_blocked_senders") { ListSectionLabel("Blocked senders") }
            }
            items(blockedSenders, key = { "blk_${it.normalizedKey}" }) { sender ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 10.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Block,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = MessageUtils.formatDisplayAddress(sender.rawAddress),
                    style = MaterialTheme.typography.bodyLarge,
                  )
                  val sub = buildList {
                    if (sender.label.isNotBlank()) add(sender.label)
                    add(MessageUtils.formatTimestamp(sender.createdAt))
                  }.joinToString(" · ")
                  Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                TextButton(
                  onClick = {
                    scope.launch {
                      container.blockedRepository.unblockSender(sender.rawAddress)
                      onShowMessage("Unblocked ${sender.rawAddress}")
                    }
                  },
                ) {
                  Text("Unblock")
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ListSectionLabel(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
  )
}

@Composable
private fun ArchiveConversationRow(
  conversation: ConversationSummary,
  onClick: () -> Unit,
  trailing: (@Composable () -> Unit)? = null,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 10.dp),
  ) {
    AvatarBadge(
      displayName = conversation.displayName,
      photoUri = conversation.photoUri,
      size = 44.dp,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = conversation.displayName,
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = "${MessageUtils.formatTimestamp(conversation.timestampMs)} · ${conversation.snippet}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    trailing?.invoke()
  }
}
