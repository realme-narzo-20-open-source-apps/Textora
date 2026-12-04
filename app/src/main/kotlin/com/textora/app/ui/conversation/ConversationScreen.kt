package com.textora.app.ui.conversation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Patterns
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.ScheduleSend
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.textora.app.data.model.ChatMessage
import com.textora.app.data.model.MessageDirection
import com.textora.app.data.model.MessageStatus
import com.textora.app.data.model.MessageUtils
import com.textora.app.ui.components.AvatarBadge
import com.textora.app.ui.components.EmptyStateView
import com.textora.app.ui.components.SheetActionRow
import java.util.Calendar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ConversationScreen(
  viewModel: ConversationViewModel,
  onBack: () -> Unit,
  onForwardMessage: (String) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val listState = rememberLazyListState()

  var showMenu by remember { mutableStateOf(false) }
  var showTemplatesSheet by remember { mutableStateOf(false) }
  var showScheduleDialog by remember { mutableStateOf(false) }
  var showSimPicker by remember { mutableStateOf(false) }
  var showDeleteThreadConfirm by remember { mutableStateOf(false) }
  var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var previewAttachmentUri by remember { mutableStateOf<String?>(null) }

  // The text field owns its cursor. It follows the ViewModel only when the draft changes
  // elsewhere (saved draft restored, cleared after sending), so a template lands with the
  // cursor at its end and fast typing is never overwritten by a lagging state.
  var draftField by remember {
    val initial = viewModel.draft.value
    mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
  }
  LaunchedEffect(viewModel) {
    viewModel.draft.collect { draft ->
      if (draft != draftField.text) draftField = TextFieldValue(draft, TextRange(draft.length))
    }
  }
  val hasDraft = draftField.text.isNotBlank()
  val segmentInfo = remember(draftField.text) { MessageUtils.calculateSmsSegments(draftField.text) }

  // The list is laid out bottom-up (newest first), so the latest messages stay in view when the
  // keyboard opens; jump back to the newest one whenever a message is added.
  LaunchedEffect(uiState.messages.size) {
    if (uiState.messages.isNotEmpty()) {
      listState.scrollToItem(0)
    }
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    contentWindowInsets = WindowInsets.statusBars,
    modifier = Modifier.imePadding(),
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
          Row(verticalAlignment = Alignment.CenterVertically) {
            AvatarBadge(
              displayName = uiState.displayName,
              photoUri = uiState.photoUri,
              size = 36.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = uiState.displayName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("conversation_title"),
              )
              val formattedAddr = MessageUtils.formatDisplayAddress(uiState.address)
              if (formattedAddr != uiState.displayName) {
                Text(
                  text = formattedAddr,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        },
        actions = {
          if (uiState.canReply) {
            IconButton(
              onClick = {
                val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", uiState.address, null))
                runCatching { context.startActivity(intent) }
              },
            ) {
              Icon(Icons.Rounded.Call, contentDescription = "Call")
            }
          }
          Box {
            IconButton(onClick = { showMenu = true }) {
              Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
            }
            DropdownMenu(
              expanded = showMenu,
              onDismissRequest = { showMenu = false },
            ) {
              DropdownMenuItem(
                text = { Text(if (uiState.isPinned) "Unpin" else "Pin to top") },
                leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                onClick = {
                  showMenu = false
                  viewModel.togglePin()
                },
              )
              DropdownMenuItem(
                text = { Text(if (uiState.isMuted) "Unmute" else "Mute notifications") },
                leadingIcon = { Icon(Icons.Rounded.NotificationsOff, contentDescription = null) },
                onClick = {
                  showMenu = false
                  viewModel.toggleMute()
                },
              )
              DropdownMenuItem(
                text = { Text(if (uiState.isArchived) "Unarchive" else "Archive") },
                leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                onClick = {
                  showMenu = false
                  viewModel.toggleArchive()
                },
              )
              DropdownMenuItem(
                text = { Text(if (uiState.isBlocked) "Unblock sender" else "Block sender") },
                leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null) },
                onClick = {
                  showMenu = false
                  viewModel.toggleBlock()
                },
              )
              if (uiState.threadId >= 0L) {
                DropdownMenuItem(
                  text = { Text("Delete conversation") },
                  leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                  onClick = {
                    showMenu = false
                    showDeleteThreadConfirm = true
                  },
                )
              }
            }
          }
        },
      )
    },
    bottomBar = {
      // The composer sits in the bottom bar so snackbars appear above it instead of covering it.
      Column(
        modifier = Modifier
          .background(MaterialTheme.colorScheme.surface)
          .navigationBarsPadding(),
      ) {
        HorizontalDivider()

        if (!uiState.canReply) {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "Sender does not support replies",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
          }
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surface)
              .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            if (uiState.sims.size > 1) {
              val activeSim = uiState.sims.firstOrNull { it.subscriptionId == uiState.selectedSubId }
                ?: uiState.sims.first()
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .padding(horizontal = 6.dp, vertical = 2.dp)
                  .clickable { showSimPicker = true },
              ) {
                Icon(
                  imageVector = Icons.Rounded.SimCard,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "${activeSim.label} · ${activeSim.carrierName}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Row(
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              IconButton(
                onClick = { showTemplatesSheet = true },
                modifier = Modifier.testTag("composer_templates_btn"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Bolt,
                  contentDescription = "Quick templates",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              OutlinedTextField(
                value = draftField,
                onValueChange = { updated ->
                  val textChanged = updated.text != draftField.text
                  draftField = updated
                  if (textChanged) viewModel.onDraftChange(updated.text)
                },
                placeholder = { Text("Text message…") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 5,
                keyboardOptions = KeyboardOptions(
                  capitalization = KeyboardCapitalization.Sentences,
                  imeAction = if (uiState.enterKeySends) ImeAction.Send else ImeAction.Default,
                ),
                keyboardActions = KeyboardActions(
                  onSend = {
                    if (uiState.enterKeySends) {
                      viewModel.sendMessage { err ->
                        if (err != null) scope.launch { snackbarHostState.showSnackbar(err) }
                      }
                    }
                  },
                ),
                modifier = Modifier
                  .weight(1f)
                  .testTag("composer_input"),
              )

              if (hasDraft) {
                IconButton(
                  onClick = { showScheduleDialog = true },
                  modifier = Modifier.testTag("composer_schedule_btn"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ScheduleSend,
                    contentDescription = "Schedule message",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              IconButton(
                onClick = {
                  viewModel.sendMessage { err ->
                    if (err != null) {
                      scope.launch { snackbarHostState.showSnackbar(err) }
                    }
                  }
                },
                enabled = hasDraft && !uiState.isSending,
                modifier = Modifier.testTag("composer_send_btn"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.Send,
                  contentDescription = "Send",
                  tint = if (hasDraft) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
                )
              }
            }

            if (uiState.showCharacterCount && draftField.text.isNotEmpty()) {
              val seg = segmentInfo
              val countLabel = buildString {
                append("${seg.remainingInSegment}")
                if (seg.segmentCount > 1) append(" · ${seg.segmentCount} SMS")
                if (seg.isUnicode) append(" · Unicode")
              }
              // Centred under the send button it describes.
              Text(
                text = countLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                  .align(Alignment.End)
                  .widthIn(min = 48.dp)
                  .padding(top = 2.dp)
                  .testTag("composer_char_count"),
              )
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background)
        .testTag("conversation_screen"),
    ) {
      val otp = uiState.latestOtp
      if (otp != null) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Text(
              text = "Verification code: $otp",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Verification code", otp))
                scope.launch { snackbarHostState.showSnackbar("Copied $otp") }
              },
            ) {
              Text("Copy")
            }
          }
        }
      }

      if (uiState.scheduledForThread.isNotEmpty()) {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            uiState.scheduledForThread.forEach { sched ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Schedule,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = sched.body,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "Scheduled · ${MessageUtils.formatFullTimestamp(sched.scheduledAtMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(onClick = { viewModel.cancelScheduled(sched.id) }) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel scheduled",
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }

      if (uiState.hasLoadedOnce && uiState.messages.isEmpty()) {
        EmptyStateView(
          icon = Icons.AutoMirrored.Rounded.Chat,
          title = "Start the conversation",
          message = "Send a message to ${uiState.displayName} below.",
          modifier = Modifier.weight(1f),
        )
      } else {
        LazyColumn(
          state = listState,
          reverseLayout = true,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .testTag("conversation_messages_list"),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
        ) {
          items(uiState.messages.asReversed(), key = { it.messageKey }) { msg ->
            MessageBubbleRow(
              message = msg,
              attachmentMaxPx = uiState.attachmentMaxPx,
              onLongClick = { selectedMessage = msg },
              onAttachmentClick = { uri -> previewAttachmentUri = uri },
            )
          }
        }
      }
    }
  }

  val msg = selectedMessage
  if (msg != null) {
    MessageActionsSheet(
      message = msg,
      onDismiss = { selectedMessage = null },
      onCopy = {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Message", msg.body))
        selectedMessage = null
        scope.launch { snackbarHostState.showSnackbar("Message copied") }
      },
      onCopyOtp = { otp ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Verification code", otp))
        selectedMessage = null
        scope.launch { snackbarHostState.showSnackbar("Copied $otp") }
      },
      onToggleStar = {
        viewModel.toggleStar(msg)
        selectedMessage = null
      },
      onForward = {
        selectedMessage = null
        onForwardMessage(msg.body)
      },
      onDelete = {
        selectedMessage = null
        viewModel.deleteMessage(msg) {
          scope.launch { snackbarHostState.showSnackbar("Set Textora as default Messages app to delete messages") }
        }
      },
    )
  }

  if (showTemplatesSheet) {
    ModalBottomSheet(onDismissRequest = { showTemplatesSheet = false }) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 8.dp),
      ) {
        Text(
          text = "Quick Templates",
          style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (uiState.quickTemplates.isEmpty()) {
          Text(
            text = "No quick templates yet. Add them in Settings > Quick Reply Templates.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
          )
        }
        uiState.quickTemplates.forEach { tpl ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                val current = draftField.text
                val updated = when {
                  current.isBlank() -> tpl.text
                  current.endsWith(" ") -> current + tpl.text
                  else -> "$current ${tpl.text}"
                }
                draftField = TextFieldValue(updated, TextRange(updated.length))
                viewModel.onDraftChange(updated)
                showTemplatesSheet = false
              }
              .padding(vertical = 12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Bolt,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(text = tpl.text, style = MaterialTheme.typography.bodyLarge)
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showScheduleDialog) {
    ScheduleSendDialog(
      onDismiss = { showScheduleDialog = false },
      onPickTime = { triggerMs ->
        showScheduleDialog = false
        viewModel.scheduleMessage(triggerMs) {
          scope.launch {
            snackbarHostState.showSnackbar("Scheduled for ${MessageUtils.formatFullTimestamp(triggerMs)}")
          }
        }
      },
    )
  }

  if (showSimPicker && uiState.sims.isNotEmpty()) {
    AlertDialog(
      onDismissRequest = { showSimPicker = false },
      title = { Text("Choose SIM for this chat") },
      text = {
        Column {
          uiState.sims.forEach { sim ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  viewModel.selectSim(sim.subscriptionId)
                  showSimPicker = false
                }
                .padding(vertical = 10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.SimCard,
                contentDescription = null,
                tint = if (sim.subscriptionId == uiState.selectedSubId) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
              )
              Spacer(modifier = Modifier.width(12.dp))
              Text(text = "${sim.label} · ${sim.carrierName}", style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showSimPicker = false }) { Text("Close") }
      },
    )
  }

  if (showDeleteThreadConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteThreadConfirm = false },
      title = { Text("Delete conversation?") },
      text = { Text("Delete all messages with ${uiState.displayName}? This cannot be undone.") },
      confirmButton = {
        TextButton(
          onClick = {
            showDeleteThreadConfirm = false
            viewModel.deleteThread(
              onDeleted = onBack,
              onNeedsDefault = {
                scope.launch { snackbarHostState.showSnackbar("Set Textora as default Messages app to delete") }
              },
            )
          },
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteThreadConfirm = false }) { Text("Cancel") }
      },
    )
  }

  val imgUri = previewAttachmentUri
  if (imgUri != null) {
    Dialog(onDismissRequest = { previewAttachmentUri = null }) {
      Surface(
        color = Color.Black,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .clickable { previewAttachmentUri = null },
      ) {
        AsyncImage(
          model = ImageRequest.Builder(context)
            .data(imgUri)
            .size(1080)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .build(),
          contentDescription = "Attachment preview",
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
  message: ChatMessage,
  attachmentMaxPx: Int,
  onLongClick: () -> Unit,
  onAttachmentClick: (String) -> Unit,
) {
  val isOutgoing = message.direction == MessageDirection.OUTGOING
  val bubbleColor = if (isOutgoing) {
    MaterialTheme.colorScheme.primaryContainer
  } else {
    MaterialTheme.colorScheme.surfaceVariant
  }
  val textColor = if (isOutgoing) {
    MaterialTheme.colorScheme.onPrimaryContainer
  } else {
    MaterialTheme.colorScheme.onSurface
  }
  val bubbleShape = if (isOutgoing) {
    RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)
  } else {
    RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp)
  }
  val context = LocalContext.current

  Column(
    horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Surface(
      color = bubbleColor,
      shape = bubbleShape,
      modifier = Modifier
        .widthIn(max = 290.dp)
        .clip(bubbleShape)
        .combinedClickable(onClick = onLongClick, onLongClick = onLongClick),
    ) {
      Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        if (message.subject.isNotBlank()) {
          Text(
            text = message.subject,
            style = MaterialTheme.typography.titleSmall,
            color = textColor,
          )
          Spacer(modifier = Modifier.height(4.dp))
        }
        message.attachments.forEach { att ->
          if (att.mimeType.startsWith("image/")) {
            val req = remember(att.contentUri, attachmentMaxPx) {
              ImageRequest.Builder(context)
                .data(att.contentUri)
                .size(attachmentMaxPx)
                .bitmapConfig(Bitmap.Config.RGB_565)
                .crossfade(false)
                .build()
            }
            AsyncImage(
              model = req,
              contentDescription = att.fileName.ifBlank { "Image attachment" },
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onAttachmentClick(att.contentUri) },
            )
            if (message.body.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
          } else {
            Text(
              text = "[${att.mimeType}] ${att.fileName}",
              style = MaterialTheme.typography.bodySmall,
              color = textColor,
            )
          }
        }
        if (message.body.isNotBlank()) {
          val body = remember(message.body) {
            linkifyBody(message.body) { url -> openLink(context, url) }
          }
          Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = textColor,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(2.dp))
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.padding(horizontal = 4.dp),
    ) {
      if (message.isStarred) {
        Icon(
          imageVector = Icons.Rounded.Star,
          contentDescription = "Starred",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(12.dp),
        )
      }
      if (message.simLabel.isNotBlank()) {
        Text(
          text = message.simLabel,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = MessageUtils.formatFullTimestamp(message.timestampMs),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (isOutgoing) {
        when (message.status) {
          MessageStatus.SENDING -> Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = "Sending",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(13.dp),
          )
          MessageStatus.SENT -> Icon(
            imageVector = Icons.Rounded.Done,
            contentDescription = "Sent",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(13.dp),
          )
          MessageStatus.DELIVERED -> Icon(
            imageVector = Icons.Rounded.DoneAll,
            contentDescription = "Delivered",
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(13.dp),
          )
          MessageStatus.FAILED -> Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = "Failed",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(13.dp),
          )
          MessageStatus.RECEIVED -> Unit
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageActionsSheet(
  message: ChatMessage,
  onDismiss: () -> Unit,
  onCopy: () -> Unit,
  onCopyOtp: (String) -> Unit,
  onToggleStar: () -> Unit,
  onForward: () -> Unit,
  onDelete: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
      Text(
        text = if (message.isMms) "MMS Message" else "SMS Message",
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        text = MessageUtils.formatFullTimestamp(message.timestampMs),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(10.dp))
      HorizontalDivider()

      val otp = message.detectedOtp
      if (otp != null) {
        SheetActionRow(Icons.Rounded.ContentCopy, "Copy OTP ($otp)") { onCopyOtp(otp) }
      }
      if (message.body.isNotBlank()) {
        SheetActionRow(Icons.Rounded.ContentCopy, "Copy text", onCopy)
        SheetActionRow(Icons.AutoMirrored.Rounded.Forward, "Forward", onForward)
      }
      SheetActionRow(
        if (message.isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
        if (message.isStarred) "Remove star" else "Star message",
        onToggleStar,
      )
      SheetActionRow(Icons.Rounded.DeleteOutline, "Delete message", onDelete)
      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}

@Composable
private fun ScheduleSendDialog(
  onDismiss: () -> Unit,
  onPickTime: (Long) -> Unit,
) {
  val now = System.currentTimeMillis()
  val evening = Calendar.getInstance().apply {
    timeInMillis = now
    set(Calendar.HOUR_OF_DAY, 20)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
  }
  // Once 8 PM has passed the option moves to tomorrow, and its label has to say so.
  val eveningIsTonight = evening.timeInMillis > now + 60_000L
  if (!eveningIsTonight) evening.add(Calendar.DAY_OF_YEAR, 1)
  val tonight8pm = evening.timeInMillis

  val tomorrow9am = Calendar.getInstance().apply {
    timeInMillis = now
    add(Calendar.DAY_OF_YEAR, 1)
    set(Calendar.HOUR_OF_DAY, 9)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
  }.timeInMillis

  val options = listOf(
    "In 15 minutes" to (now + 15 * 60_000L),
    "In 1 hour" to (now + 60 * 60_000L),
    (if (eveningIsTonight) "Tonight at 8:00 PM" else "Tomorrow at 8:00 PM") to tonight8pm,
    "Tomorrow at 9:00 AM" to tomorrow9am,
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Schedule message") },
    text = {
      Column {
        options.forEach { (label, targetMs) ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onPickTime(targetMs) }
              .padding(vertical = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Schedule,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text(text = label, style = MaterialTheme.typography.bodyLarge)
              Text(
                text = MessageUtils.formatFullTimestamp(targetMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

private val linkStyles = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.Underline))

/** Underlines web links in a message so a tap opens them instead of the message menu. */
private fun linkifyBody(body: String, onOpen: (String) -> Unit): AnnotatedString {
  val matcher = Patterns.WEB_URL.matcher(body)
  if (!matcher.find()) return AnnotatedString(body)
  matcher.reset()
  return buildAnnotatedString {
    append(body)
    while (matcher.find()) {
      val start = matcher.start()
      // The domain of an e-mail address is not a link on its own.
      if (start > 0 && body[start - 1] == '@') continue
      var end = matcher.end()
      while (end > start && body[end - 1] in ".,;:!?'\"") end--
      if (end > start && body[end - 1] == ')' && '(' !in body.substring(start, end)) end--
      if (end <= start) continue
      val url = body.substring(start, end)
      addLink(
        LinkAnnotation.Clickable(tag = url, styles = linkStyles) { onOpen(url) },
        start,
        end,
      )
    }
  }
}

private fun openLink(context: Context, url: String) {
  val uri = Uri.parse(if (url.contains("://")) url else "https://$url").normalizeScheme()
  runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}
