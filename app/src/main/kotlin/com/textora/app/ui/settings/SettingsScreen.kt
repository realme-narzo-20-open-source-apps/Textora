package com.textora.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.textora.app.BuildConfig
import com.textora.app.core.AppContainer
import com.textora.app.core.DeviceOptimizer
import com.textora.app.data.local.QuickTemplateEntity
import com.textora.app.data.model.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoilApi::class)
@Composable
fun SettingsScreen(
  container: AppContainer,
  onOpenBlockedSenders: () -> Unit,
  onRequestDefaultSms: () -> Unit,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  val settings by container.settingsStore.settings.collectAsStateWithLifecycle()
  val blockedList by container.blockedRepository.blockedSenders.collectAsStateWithLifecycle(emptyList())
  val templates by remember { container.database.quickTemplateDao().observeAll() }
    .collectAsStateWithLifecycle(emptyList())
  var deviceProfile by remember { mutableStateOf(DeviceOptimizer.inspect(context)) }

  LifecycleResumeEffect(Unit) {
    deviceProfile = DeviceOptimizer.inspect(context)
    onPauseOrDispose { }
  }
  val sims = remember { container.simRepository.getActiveSims() }

  var showSimDialog by remember { mutableStateOf(false) }
  var showTemplatesDialog by remember { mutableStateOf(false) }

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
          Text(
            text = "Settings",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.testTag("settings_title"),
          )
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .background(MaterialTheme.colorScheme.background)
        .padding(bottom = 24.dp),
    ) {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp),
      ) {
        Column(modifier = Modifier.padding(start = 14.dp, top = 6.dp, end = 4.dp, bottom = 14.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Memory,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Device Hardware Optimization",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { deviceProfile = DeviceOptimizer.inspect(context) }) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Refresh device stats",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Text(
            text = "${deviceProfile.displayLabel} · ${deviceProfile.androidVersion}",
            style = MaterialTheme.typography.bodyMedium,
          )
          val rgbLabel = if (deviceProfile.useRgb565Images) "RGB_565" else "ARGB_8888"
          val batteryLabel = if (deviceProfile.isBatteryOptimizationExempt) "unrestricted" else "battery restricted"
          val roleLabel = if (deviceProfile.isDefaultSmsApp) "Default Messages" else "Companion mode"
          Text(
            text = "RAM: ${deviceProfile.availableRamMb} MB free of ${deviceProfile.totalRamMb} MB · ${deviceProfile.screenWidthPx}×${deviceProfile.screenHeightPx}\n" +
              "Image decode: ${deviceProfile.avatarMaxPx}px $rgbLabel · Cache: ${deviceProfile.coilDiskCacheMb} MB\n" +
              "Background messaging: $batteryLabel · Role: $roleLabel",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 10.dp),
          )
        }
      }

      SectionTitle("Messaging & SIM")

      SettingRow(
        title = "Default Messages App",
        subtitle = if (deviceProfile.isDefaultSmsApp) {
          "Textora handles incoming SMS, MMS, and quick replies"
        } else {
          "Tap to set Textora as your default Messages app"
        },
        onClick = onRequestDefaultSms,
        modifier = Modifier.testTag("setting_default_sms"),
      )

      val activeSim = sims.firstOrNull { it.subscriptionId == settings.preferredSimSubId }
      val simSummary = activeSim?.let { "${it.label} · ${it.carrierName}" }
        ?: "Follow system default"
      SettingRow(
        title = "Preferred Sending SIM",
        subtitle = simSummary,
        onClick = { showSimDialog = true },
        modifier = Modifier.testTag("setting_preferred_sim"),
      )

      SwitchSettingRow(
        title = "Delivery Reports",
        subtitle = "Request carrier delivery confirmation when sending SMS",
        checked = settings.deliveryReportsEnabled,
        onCheckedChange = container.settingsStore::setDeliveryReportsEnabled,
        tag = "switch_delivery_reports",
      )

      SwitchSettingRow(
        title = "Character & Segment Counter",
        subtitle = "Show remaining GSM/Unicode characters and SMS part count while typing",
        checked = settings.showCharacterCount,
        onCheckedChange = container.settingsStore::setShowCharacterCount,
        tag = "switch_char_count",
      )

      SwitchSettingRow(
        title = "Smart Verification Code Detection",
        subtitle = "Highlight verification codes on incoming messages for one-tap copy",
        checked = settings.otpDetectionEnabled,
        onCheckedChange = container.settingsStore::setOtpDetectionEnabled,
        tag = "switch_otp_detection",
      )

      SwitchSettingRow(
        title = "Unarchive on New Message",
        subtitle = "Move archived threads back to Inbox when a new message arrives",
        checked = settings.autoUnarchiveOnMessage,
        onCheckedChange = container.settingsStore::setAutoUnarchiveOnMessage,
        tag = "switch_auto_unarchive",
      )

      SwitchSettingRow(
        title = "Enter Key Sends Message",
        subtitle = "Use the keyboard action button to send directly",
        checked = settings.enterKeySendsMessage,
        onCheckedChange = container.settingsStore::setEnterKeySendsMessage,
        tag = "switch_enter_sends",
      )

      SettingRow(
        title = "Quick Reply Templates",
        subtitle = if (templates.size == 1) {
          "1 saved reply ready for one-tap insertion"
        } else {
          "${templates.size} saved replies ready for one-tap insertion"
        },
        onClick = { showTemplatesDialog = true },
        modifier = Modifier.testTag("setting_quick_templates"),
      )

      SettingRow(
        title = "Uninterrupted Background Messaging",
        subtitle = if (deviceProfile.isBatteryOptimizationExempt) {
          "Battery use is unrestricted"
        } else {
          "Battery use is restricted; tap to open battery settings"
        },
        onClick = { DeviceOptimizer.openBatteryOptimizationSettings(context) },
        modifier = Modifier.testTag("setting_battery_opt"),
      )

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      SectionTitle("Blocking & Privacy")

      SwitchSettingRow(
        title = "Block Unknown Senders",
        subtitle = "Silently filter incoming phone numbers not saved in Contacts",
        checked = settings.blockUnknownSenders,
        onCheckedChange = container.settingsStore::setBlockUnknownSenders,
        tag = "switch_block_unknown",
      )

      SettingRow(
        title = "Manage Blocked Senders",
        subtitle = if (blockedList.size == 1) {
          "1 sender blocked on this device"
        } else {
          "${blockedList.size} senders blocked on this device"
        },
        onClick = onOpenBlockedSenders,
        modifier = Modifier.testTag("setting_blocked_senders"),
      )

      SettingRow(
        title = "Clear Search History",
        subtitle = "Remove recent search queries stored on this device",
        onClick = {
          scope.launch {
            container.database.searchHistoryDao().clearAll()
            snackbarHostState.showSnackbar("Search history cleared")
          }
        },
      )

      SettingRow(
        title = "Clear Media Cache",
        subtitle = "Free cached contact photos and MMS preview thumbnails",
        onClick = {
          scope.launch(Dispatchers.IO) {
            context.imageLoader.diskCache?.clear()
          }
          context.imageLoader.memoryCache?.clear()
          scope.launch { snackbarHostState.showSnackbar("Media cache cleared") }
        },
      )

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      SectionTitle("Appearance")

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
      ) {
        ThemePreference.entries.forEach { pref ->
          FilterChip(
            selected = settings.themePreference == pref,
            onClick = { container.settingsStore.setThemePreference(pref) },
            label = { Text(pref.name.lowercase().replaceFirstChar { it.uppercase() }) },
            modifier = Modifier.testTag("theme_${pref.name.lowercase()}"),
          )
        }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      SectionTitle("About")
      SettingRow(
        title = "Textora v${BuildConfig.VERSION_NAME}",
        subtitle = "Powered by Android Telephony & Jetpack Compose",
        onClick = null,
      )
    }
  }

  if (showSimDialog) {
    val options = listOf(-1 to "System Default") +
      sims.map { it.subscriptionId to "${it.label} (${it.carrierName})" }

    AlertDialog(
      onDismissRequest = { showSimDialog = false },
      title = { Text("Preferred Sending SIM") },
      text = {
        Column {
          options.forEach { (subId, label) ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  container.settingsStore.setPreferredSimSubId(subId)
                  showSimDialog = false
                }
                .padding(vertical = 6.dp),
            ) {
              RadioButton(
                selected = settings.preferredSimSubId == subId,
                onClick = {
                  container.settingsStore.setPreferredSimSubId(subId)
                  showSimDialog = false
                },
              )
              Text(text = label, style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showSimDialog = false }) { Text("Close") }
      },
    )
  }

  if (showTemplatesDialog) {
    QuickTemplatesDialog(
      templates = templates,
      onAdd = { text ->
        scope.launch {
          container.database.quickTemplateDao().upsert(
            QuickTemplateEntity(text = text, sortOrder = templates.size),
          )
        }
      },
      onDelete = { id ->
        scope.launch { container.database.quickTemplateDao().deleteById(id) }
      },
      onDismiss = { showTemplatesDialog = false },
    )
  }
}

@Composable
private fun QuickTemplatesDialog(
  templates: List<QuickTemplateEntity>,
  onAdd: (String) -> Unit,
  onDelete: (Long) -> Unit,
  onDismiss: () -> Unit,
) {
  var draft by remember { mutableStateOf("") }
  fun addDraft() {
    val clean = draft.trim()
    if (clean.isNotEmpty()) {
      onAdd(clean)
      draft = ""
    }
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Quick Reply Templates") },
    text = {
      // Scrolls so the add field stays reachable however many templates are saved.
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
      ) {
        templates.forEach { item ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = item.text,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onDelete(item.id) }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete")
            }
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            placeholder = { Text("Add quick template…") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
              capitalization = KeyboardCapitalization.Sentences,
              imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { addDraft() }),
            modifier = Modifier.weight(1f).testTag("quick_template_input"),
          )
          TextButton(
            onClick = ::addDraft,
            enabled = draft.isNotBlank(),
            modifier = Modifier.testTag("quick_template_add"),
          ) {
            Text("Add")
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Done") }
    },
  )
}

@Composable
private fun SectionTitle(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
  )
}

@Composable
private fun SettingRow(
  title: String,
  subtitle: String,
  onClick: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .let { if (onClick != null) it.clickable(onClick = onClick) else it }
      .padding(horizontal = 16.dp, vertical = 12.dp),
  ) {
    Text(text = title, style = MaterialTheme.typography.bodyLarge)
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun SwitchSettingRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  tag: String? = null,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .then(if (tag != null) Modifier.testTag(tag) else Modifier)
      .fillMaxWidth()
      .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
      .padding(horizontal = 16.dp, vertical = 10.dp),
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(text = title, style = MaterialTheme.typography.bodyLarge)
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = null)
  }
}
