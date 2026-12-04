package com.textora.app.ui.starred

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textora.app.core.AppContainer
import com.textora.app.data.model.MessageUtils
import com.textora.app.ui.components.EmptyStateView
import kotlinx.coroutines.launch

private enum class SavedTab(val label: String) {
  STARRED("Starred"),
  SCHEDULED("Scheduled"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarredScreen(
  container: AppContainer,
  onOpenThread: (threadId: Long, address: String, displayName: String) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val starred by remember { container.database.starredMessageDao().observeAll() }
    .collectAsStateWithLifecycle(emptyList())
  val scheduled by remember { container.database.scheduledMessageDao().observeAll() }
    .collectAsStateWithLifecycle(emptyList())
  var selectedTab by remember { mutableStateOf(SavedTab.STARRED) }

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
              text = "Saved",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.testTag("starred_title"),
            )
            Text(
              text = "${starred.size} starred · ${scheduled.size} scheduled",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
        SavedTab.entries.forEach { tab ->
          FilterChip(
            selected = selectedTab == tab,
            onClick = { selectedTab = tab },
            label = { Text(tab.label) },
            modifier = Modifier.testTag("saved_filter_${tab.name.lowercase()}"),
          )
        }
      }

      if (selectedTab == SavedTab.STARRED) {
        if (starred.isEmpty()) {
          EmptyStateView(
            icon = Icons.Rounded.StarBorder,
            title = "No starred messages",
            message = "Long-press any message inside a conversation to star it for quick access.",
            modifier = Modifier.weight(1f).testTag("starred_empty_state"),
          )
        } else {
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(starred, key = { it.messageKey }) { item ->
              Surface(
                onClick = { onOpenThread(item.threadId, item.address, item.displayName) },
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(14.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                      imageVector = Icons.Rounded.Star,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = item.displayName,
                      style = MaterialTheme.typography.titleSmall,
                      modifier = Modifier.weight(1f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = MessageUtils.formatFullTimestamp(item.timestampMs),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = item.body,
                    style = MaterialTheme.typography.bodyLarge,
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    IconButton(
                      onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Message", item.body))
                        onShowMessage("Copied")
                      },
                    ) {
                      Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                      onClick = {
                        scope.launch { container.database.starredMessageDao().deleteByKey(item.messageKey) }
                      },
                    ) {
                      Icon(Icons.Rounded.DeleteOutline, contentDescription = "Unstar", modifier = Modifier.size(18.dp))
                    }
                  }
                }
              }
            }
          }
        }
      } else {
        if (scheduled.isEmpty()) {
          EmptyStateView(
            icon = Icons.Rounded.Schedule,
            title = "No scheduled messages",
            message = "Tap the schedule icon next to the send button in any chat to send a message later.",
            modifier = Modifier.weight(1f).testTag("scheduled_empty_state"),
          )
        } else {
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(scheduled, key = { "sch_${it.id}" }) { item ->
              Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(14.dp),
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.displayName,
                      style = MaterialTheme.typography.titleSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = item.body,
                      style = MaterialTheme.typography.bodyMedium,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = "${item.status.lowercase().replaceFirstChar { it.uppercase() }} · ${MessageUtils.formatFullTimestamp(item.scheduledAtMs)}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(
                    onClick = {
                      scope.launch { container.scheduledMessageManager.delete(item.id) }
                    },
                  ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete scheduled")
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
