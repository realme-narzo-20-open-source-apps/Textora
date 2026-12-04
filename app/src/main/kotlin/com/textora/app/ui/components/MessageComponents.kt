package com.textora.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.textora.app.data.model.MessageUtils

@Composable
fun AvatarBadge(
  displayName: String,
  photoUri: String?,
  size: Dp = 44.dp,
  maxDecodePx: Int = 192,
  cornerRadius: Dp? = null,
  modifier: Modifier = Modifier,
) {
  val shape = if (cornerRadius != null) RoundedCornerShape(cornerRadius) else CircleShape
  val containerBg = MaterialTheme.colorScheme.primaryContainer
  val containerFg = MaterialTheme.colorScheme.onPrimaryContainer
  val initial = displayName.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar()

  if (!photoUri.isNullOrBlank()) {
    val context = LocalContext.current
    val request = remember(photoUri, maxDecodePx) {
      ImageRequest.Builder(context)
        .data(photoUri)
        .size(maxDecodePx)
        .bitmapConfig(Bitmap.Config.RGB_565)
        .crossfade(false)
        .build()
    }
    AsyncImage(
      model = request,
      contentDescription = displayName,
      contentScale = ContentScale.Crop,
      modifier = modifier
        .size(size)
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceVariant),
    )
  } else {
    Box(
      contentAlignment = Alignment.Center,
      modifier = modifier
        .size(size)
        .clip(shape)
        .background(containerBg),
    ) {
      if (initial != null) {
        Text(
          text = initial.toString(),
          style = if (size >= 56.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
          color = containerFg,
          fontWeight = FontWeight.SemiBold,
        )
      } else {
        Icon(
          imageVector = Icons.Rounded.Person,
          contentDescription = null,
          tint = containerFg,
          modifier = Modifier.size(size * 0.55f),
        )
      }
    }
  }
}

@Composable
fun EmptyStateView(
  icon: ImageVector,
  title: String,
  message: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(56.dp),
      )
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (actionLabel != null && onAction != null) {
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onAction) {
          Text(actionLabel)
        }
      }
    }
  }
}

@Composable
fun SectionHeader(
  title: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)
      .heightIn(min = 48.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (actionLabel != null && onAction != null) {
      TextButton(onClick = onAction) {
        Text(text = actionLabel, color = MaterialTheme.colorScheme.primary)
      }
    }
  }
}

@Composable
fun PermissionSetupCard(
  title: String,
  message: String,
  actionLabel: String,
  onAction: () -> Unit,
  onDismiss: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = RoundedCornerShape(14.dp),
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp, vertical = 6.dp),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(10.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(onClick = onAction) {
          Text(actionLabel)
        }
        if (onDismiss != null) {
          TextButton(onClick = onDismiss) {
            Text("Not now")
          }
        }
      }
    }
  }
}

@Composable
fun BlockSenderDialog(
  initialAddress: String = "",
  onDismiss: () -> Unit,
  onBlock: (address: String, label: String) -> Unit,
) {
  var address by remember(initialAddress) { mutableStateOf(initialAddress) }
  var label by remember { mutableStateOf("") }
  val canSave = address.trim().isNotEmpty()

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Block sender") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = address,
          onValueChange = { address = it },
          label = { Text("Number or sender ID") },
          placeholder = { Text("Phone number or VM-SENDER…") },
          singleLine = true,
          // The default Next action moves focus to the reason field. The dialog has its own
          // window, so a focus manager read outside the dialog could not reach that field.
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("block_dialog_address"),
        )
        OutlinedTextField(
          value = label,
          onValueChange = { label = it },
          label = { Text("Reason (optional)") },
          placeholder = { Text("Promotional, unwanted…") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
          ),
          keyboardActions = KeyboardActions(
            onDone = { if (canSave) onBlock(address.trim(), label.trim()) },
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("block_dialog_label"),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onBlock(address.trim(), label.trim()) },
        enabled = canSave,
        modifier = Modifier.testTag("block_dialog_confirm"),
      ) {
        Text("Block")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun ContactFormDialog(
  title: String,
  initialName: String = "",
  initialNumber: String = "",
  onDismiss: () -> Unit,
  onSave: (name: String, number: String) -> Unit,
) {
  var name by remember(initialName) { mutableStateOf(initialName) }
  var number by remember(initialNumber) { mutableStateOf(initialNumber) }
  val canSave = name.isNotBlank() && MessageUtils.isSendableAddress(number)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Name") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Next,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_form_name"),
        )
        OutlinedTextField(
          value = number,
          onValueChange = { number = it },
          label = { Text("Phone number") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Phone,
            imeAction = ImeAction.Done,
          ),
          keyboardActions = KeyboardActions(
            onDone = { if (canSave) onSave(name.trim(), number.trim()) },
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_form_number"),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onSave(name.trim(), number.trim()) },
        enabled = canSave,
        modifier = Modifier.testTag("contact_form_save"),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun SheetActionRow(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(vertical = 12.dp),
  ) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
    Spacer(modifier = Modifier.width(14.dp))
    Text(text = label, style = MaterialTheme.typography.bodyLarge)
  }
}
