package com.textora.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textora.app.core.DeviceOptimizer
import com.textora.app.data.model.MessageUtils
import com.textora.app.data.model.ThemePreference
import com.textora.app.ui.theme.TextoraTheme

class MainActivity : ComponentActivity() {

  private var pendingNav by mutableStateOf<PendingNavigation?>(null)

  private val permissionsLauncher = registerForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions(),
  ) {
    val app = application as TextoraApp
    app.container.contactsRepository.onPermissionsUpdated()
    app.container.smsMmsRepository.onPermissionsUpdated()
  }

  private val defaultSmsLauncher = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult(),
  ) {
    val app = application as TextoraApp
    app.container.smsMmsRepository.refresh()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    handleIntent(intent)

    val app = application as TextoraApp

    setContent {
      val settings by app.container.settingsStore.settings.collectAsStateWithLifecycle()
      val isDark = when (settings.themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
      }
      TextoraTheme(darkTheme = isDark) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          TextoraRoot(
            container = app.container,
            pendingNav = pendingNav,
            onClearPendingNav = { pendingNav = null },
            onRequestPermissions = { requestMessageAndContactPermissions() },
            onRequestDefaultSms = { requestDefaultSmsRole() },
          )
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    val app = application as TextoraApp
    app.container.contactsRepository.onPermissionsUpdated()
    app.container.smsMmsRepository.onPermissionsUpdated()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIntent(intent)
  }

  private fun handleIntent(intent: Intent?) {
    if (intent == null) return
    val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
    val extraAddr = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
    val extraName = intent.getStringExtra(EXTRA_DISPLAY_NAME).orEmpty()
    if (threadId >= 0L || extraAddr.isNotBlank()) {
      pendingNav = PendingNavigation(
        threadId = threadId,
        address = extraAddr,
        displayName = extraName,
      )
      return
    }

    when (intent.action) {
      Intent.ACTION_SENDTO, Intent.ACTION_VIEW, Intent.ACTION_SEND -> {
        val rawAddr = intent.data?.schemeSpecificPart.orEmpty().substringBefore('?')
        val addr = MessageUtils.normalizeAddress(rawAddr)
        val body = intent.getStringExtra("sms_body")
          ?: intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (addr.isNotBlank() || body.isNotBlank()) {
          pendingNav = PendingNavigation(address = addr, body = body)
        }
      }
    }
  }

  fun requestMessageAndContactPermissions() {
    val required = buildList {
      add(Manifest.permission.READ_SMS)
      add(Manifest.permission.SEND_SMS)
      add(Manifest.permission.RECEIVE_SMS)
      add(Manifest.permission.READ_CONTACTS)
      add(Manifest.permission.WRITE_CONTACTS)
      add(Manifest.permission.READ_PHONE_STATE)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
    val missing = required.filter {
      ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
    }
    if (missing.isNotEmpty()) {
      permissionsLauncher.launch(missing.toTypedArray())
    }
  }

  private fun requestDefaultSmsRole() {
    val intent = DeviceOptimizer.buildDefaultSmsIntent(this) ?: return
    runCatching { defaultSmsLauncher.launch(intent) }
  }

  companion object {
    const val EXTRA_THREAD_ID = "com.textora.app.EXTRA_THREAD_ID"
    const val EXTRA_ADDRESS = "com.textora.app.EXTRA_ADDRESS"
    const val EXTRA_DISPLAY_NAME = "com.textora.app.EXTRA_DISPLAY_NAME"
  }
}
