package com.textora.app.ui.inbox

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textora.app.data.model.ConversationSummary
import com.textora.app.data.model.InboxFilter
import com.textora.app.data.model.MessageUtils
import com.textora.app.ui.components.AvatarBadge
import com.textora.app.ui.components.EmptyStateView
import com.textora.app.ui.components.PermissionSetupCard
import com.textora.app.ui.components.SheetActionRow
import com.textora.app.ui.theme.CrimsonRed
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun InboxScreen(
  viewModel: InboxViewModel,
  onOpenConversation: (ConversationSummary) -> Unit,
  onComposeNew: () -> Unit,
  onOpenSearch: () -> Unit,
  onOpenSettings: () -> Unit,
  onRequestPermissions: () -> Unit,
  onRequestDefaultSms: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  // Snackbars live in this screen's Scaffold so the compose FAB moves up instead of being covered.
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val onShowMessage: (String) -> Unit = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
  var sheetConv by remember { mutableStateOf<ConversationSummary?>(null) }
  var deleteTarget by remember { mutableStateOf<ConversationSummary?>(null) }

  LifecycleResumeEffect(viewModel) {
    viewModel.refreshDeviceStatus()
    onPauseOrDispose { }
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    contentWindowInsets = WindowInsets.statusBars,
    floatingActionButton = {
      FloatingActionButton(
        onClick = onComposeNew,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = Color.White,
        modifier = Modifier.testTag("inbox_compose_fab"),
      ) {
        Icon(Icons.Rounded.Edit, contentDescription = "Start chat")
      }
    },
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
        title = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CrimsonRed),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Chat,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Textora",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
          }
        },
        actions = {
          IconButton(
            onClick = { viewModel.refresh() },
            modifier = Modifier.testTag("inbox_refresh_btn"),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
          }
          IconButton(
            onClick = onOpenSearch,
            modifier = Modifier.testTag("inbox_search_btn"),
          ) {
            Icon(Icons.Rounded.Search, contentDescription = "Search")
          }
          IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("inbox_settings_btn"),
          ) {
            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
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
        .testTag("inbox_screen"),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 12.dp, vertical = 4.dp),
      ) {
        InboxFilter.entries.forEach { filter ->
          val labelText = if (filter == InboxFilter.UNREAD && uiState.totalUnreadCount > 0) {
            "${filter.label} (${uiState.totalUnreadCount})"
          } else {
            filter.label
          }
          FilterChip(
            selected = uiState.activeFilter == filter,
            onClick = { viewModel.setFilter(filter) },
            label = { Text(labelText) },
            modifier = Modifier.testTag("inbox_filter_${filter.name.lowercase()}"),
          )
        }
        if (uiState.totalUnreadCount > 0 && uiState.isDefaultSmsApp) {
          FilterChip(
            selected = false,
            onClick = {
              viewModel.markAllRead {
                onShowMessage("Set Textora as default Messages app to mark read")
              }
            },
            leadingIcon = {
              Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text("Mark all read") },
            modifier = Modifier.testTag("inbox_mark_all_read"),
          )
        }
      }

      PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.weight(1f),
      ) {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .testTag("inbox_list"),
          contentPadding = PaddingValues(bottom = 84.dp),
        ) {
          if (!uiState.hasSmsPermission) {
            item(key = "perm_card") {
              PermissionSetupCard(
                title = "Enable Messages & Contacts Access",
                message = "Allow Textora to display your conversations, detect verification codes, and send SMS from this device.",
                actionLabel = "Grant Access",
                onAction = onRequestPermissions,
                modifier = Modifier.testTag("inbox_permission_card"),
              )
            }
          } else if (!uiState.isDefaultSmsApp && !uiState.defaultSmsPromptDismissed) {
            item(key = "default_sms_card") {
              PermissionSetupCard(
                title = "Set Textora as Default Messages",
                message = "Receive incoming SMS notifications, reply directly, and manage read status or deletions.",
                actionLabel = "Set Default",
                onAction = onRequestDefaultSms,
                onDismiss = { viewModel.dismissDefaultSmsPrompt() },
                modifier = Modifier.testTag("inbox_default_sms_card"),
              )
            }
          }

          if (uiState.items.isEmpty() && uiState.hasSmsPermission) {
            // Until the first load finishes the list stays blank rather than claiming it is empty.
            if (uiState.hasLoaded) item(key = "empty") {
              EmptyStateView(
                icon = Icons.AutoMirrored.Rounded.Chat,
                title = if (uiState.activeFilter == InboxFilter.ALL) "No messages yet" else "No matching threads",
                message = if (uiState.activeFilter == InboxFilter.ALL) {
                  "Tap the compose button to start a new SMS conversation."
                } else {
                  "No conversations match the ${uiState.activeFilter.label} filter."
                },
                actionLabel = if (uiState.activeFilter == InboxFilter.ALL) "Start Chat" else "Show All",
                onAction = if (uiState.activeFilter == InboxFilter.ALL) onComposeNew else {
                  { viewModel.setFilter(InboxFilter.ALL) }
                },
                modifier = Modifier
                  .fillParentMaxSize()
                  .testTag("inbox_empty_state"),
              )
            }
          } else {
            items(uiState.items, key = { "thread_${it.threadId}_${it.address}" }) { conv ->
              ConversationRow(
                conversation = conv,
                avatarMaxPx = uiState.avatarMaxPx,
                onClick = { onOpenConversation(conv) },
                onLongClick = { sheetConv = conv },
                onCopyOtp = { otp ->
                  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                  cm?.setPrimaryClip(ClipData.newPlainText("Verification code", otp))
                  onShowMessage("Copied $otp")
                },
              )
            }
          }
        }
      }
    }
  }

  val selected = sheetConv
  if (selected != null) {
    ConversationActionsSheet(
      conversation = selected,
      onDismiss = { sheetConv = null },
      onTogglePin = {
        viewModel.togglePin(selected)
        sheetConv = null
      },
      onToggleRead = {
        viewModel.toggleRead(selected) {
          onShowMessage("Set Textora as default Messages app to change read state")
        }
        sheetConv = null
      },
      onToggleMute = {
        viewModel.toggleMute(selected)
        sheetConv = null
      },
      onArchive = {
        viewModel.archive(selected)
        sheetConv = null
        onShowMessage("Archived ${selected.displayName}")
      },
      onBlock = {
        viewModel.blockSender(selected)
        sheetConv = null
        onShowMessage("Blocked ${selected.displayName}")
      },
      onDelete = {
        sheetConv = null
        deleteTarget = selected
      },
    )
  }

  val del = deleteTarget
  if (del != null) {
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      title = { Text("Delete conversation?") },
      text = { Text("Delete all messages with ${del.displayName}? This cannot be undone.") },
      confirmButton = {
        TextButton(
          onClick = {
            deleteTarget = null
            viewModel.deleteThread(del) {
              onShowMessage("Set Textora as default Messages app to delete threads")
            }
          },
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { deleteTarget = null }) {
          Text("Cancel")
        }
      },
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
  conversation: ConversationSummary,
  avatarMaxPx: Int,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onCopyOtp: (String) -> Unit,
) {
  val isUnread = conversation.unreadCount > 0
  val subtitleText = when {
    conversation.draftText.isNotBlank() -> "Draft: ${conversation.draftText}"
    else -> conversation.snippet
  }
  val subtitleColor = if (conversation.draftText.isNotBlank()) {
    MaterialTheme.colorScheme.primary
  } else if (isUnread) {
    MaterialTheme.colorScheme.onSurface
  } else {
    MaterialTheme.colorScheme.onSurfaceVariant
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .combinedClickable(onClick = onClick, onLongClick = onLongClick)
      .padding(horizontal = 14.dp, vertical = 11.dp),
  ) {
    AvatarBadge(
      displayName = conversation.displayName,
      photoUri = conversation.photoUri,
      size = 46.dp,
      maxDecodePx = avatarMaxPx,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = conversation.displayName,
          style = MaterialTheme.typography.bodyLarge.copy(
            fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Medium,
          ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(6.dp))
        if (conversation.isPinned) {
          Icon(
            imageVector = Icons.Rounded.PushPin,
            contentDescription = "Pinned",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
        }
        if (conversation.isMuted) {
          Icon(
            imageVector = Icons.Rounded.NotificationsOff,
            contentDescription = "Muted",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
          text = MessageUtils.formatTimestamp(conversation.timestampMs),
          style = MaterialTheme.typography.bodySmall,
          color = if (isUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.height(3.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = buildString {
            if (conversation.simLabel.isNotBlank()) {
              append("${conversation.simLabel} · ")
            }
            append(subtitleText)
          },
          style = MaterialTheme.typography.bodyMedium.copy(
            fontWeight = if (isUnread) FontWeight.Medium else FontWeight.Normal,
          ),
          color = subtitleColor,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (isUnread) {
          Spacer(modifier = Modifier.width(8.dp))
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primary)
              .padding(horizontal = 6.dp),
          ) {
            Text(
              text = if (conversation.unreadCount > 99) "99+" else conversation.unreadCount.toString(),
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
            )
          }
        }
      }
      val otp = conversation.detectedOtp
      if (otp != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCopyOtp(otp) },
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Copy OTP $otp",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversationActionsSheet(
  conversation: ConversationSummary,
  onDismiss: () -> Unit,
  onTogglePin: () -> Unit,
  onToggleRead: () -> Unit,
  onToggleMute: () -> Unit,
  onArchive: () -> Unit,
  onBlock: () -> Unit,
  onDelete: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
      Text(
        text = conversation.displayName,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        text = MessageUtils.formatDisplayAddress(conversation.address),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(12.dp))
      HorizontalDivider()
      SheetActionRow(
        icon = Icons.Rounded.PushPin,
        label = if (conversation.isPinned) "Unpin conversation" else "Pin to top",
        onClick = onTogglePin,
      )
      SheetActionRow(
        icon = if (conversation.unreadCount > 0) Icons.Rounded.MarkChatRead else Icons.Rounded.MarkChatUnread,
        label = if (conversation.unreadCount > 0) "Mark as read" else "Mark as unread",
        onClick = onToggleRead,
      )
      SheetActionRow(
        icon = Icons.Rounded.NotificationsOff,
        label = if (conversation.isMuted) "Unmute notifications" else "Mute notifications",
        onClick = onToggleMute,
      )
      SheetActionRow(
        icon = Icons.Rounded.Archive,
        label = "Archive conversation",
        onClick = onArchive,
      )
      SheetActionRow(
        icon = Icons.Rounded.Block,
        label = "Block sender",
        onClick = onBlock,
      )
      SheetActionRow(
        icon = Icons.Rounded.DeleteOutline,
        label = "Delete conversation",
        onClick = onDelete,
      )
      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}
