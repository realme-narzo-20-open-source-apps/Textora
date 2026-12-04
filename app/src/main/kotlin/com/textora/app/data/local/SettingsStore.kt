package com.textora.app.data.local

import android.content.Context
import android.content.SharedPreferences
import com.textora.app.data.model.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AppSettings(
  val themePreference: ThemePreference = ThemePreference.DARK,
  val deliveryReportsEnabled: Boolean = false,
  val showCharacterCount: Boolean = true,
  val otpDetectionEnabled: Boolean = true,
  val autoUnarchiveOnMessage: Boolean = true,
  val blockUnknownSenders: Boolean = false,
  val preferredSimSubId: Int = -1,
  val defaultSmsPromptDismissed: Boolean = false,
  val enterKeySendsMessage: Boolean = false,
)

class SettingsStore(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences("textora_settings", Context.MODE_PRIVATE)

  private val _settings = MutableStateFlow(load())
  val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  private fun load(): AppSettings {
    val themeName = prefs.getString(KEY_THEME, ThemePreference.DARK.name) ?: ThemePreference.DARK.name
    val theme = runCatching { ThemePreference.valueOf(themeName) }.getOrDefault(ThemePreference.DARK)
    return AppSettings(
      themePreference = theme,
      deliveryReportsEnabled = prefs.getBoolean(KEY_DELIVERY_REPORTS, false),
      showCharacterCount = prefs.getBoolean(KEY_SHOW_CHAR_COUNT, true),
      otpDetectionEnabled = prefs.getBoolean(KEY_OTP_DETECTION, true),
      autoUnarchiveOnMessage = prefs.getBoolean(KEY_AUTO_UNARCHIVE, true),
      blockUnknownSenders = prefs.getBoolean(KEY_BLOCK_UNKNOWN, false),
      preferredSimSubId = prefs.getInt(KEY_PREFERRED_SIM_SUB_ID, -1),
      defaultSmsPromptDismissed = prefs.getBoolean(KEY_DEFAULT_SMS_DISMISSED, false),
      enterKeySendsMessage = prefs.getBoolean(KEY_ENTER_SENDS, false),
    )
  }

  fun setThemePreference(preference: ThemePreference) {
    prefs.edit().putString(KEY_THEME, preference.name).apply()
    _settings.update { it.copy(themePreference = preference) }
  }

  fun setDeliveryReportsEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_DELIVERY_REPORTS, enabled).apply()
    _settings.update { it.copy(deliveryReportsEnabled = enabled) }
  }

  fun setShowCharacterCount(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_SHOW_CHAR_COUNT, enabled).apply()
    _settings.update { it.copy(showCharacterCount = enabled) }
  }

  fun setOtpDetectionEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_OTP_DETECTION, enabled).apply()
    _settings.update { it.copy(otpDetectionEnabled = enabled) }
  }

  fun setAutoUnarchiveOnMessage(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_AUTO_UNARCHIVE, enabled).apply()
    _settings.update { it.copy(autoUnarchiveOnMessage = enabled) }
  }

  fun setBlockUnknownSenders(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_BLOCK_UNKNOWN, enabled).apply()
    _settings.update { it.copy(blockUnknownSenders = enabled) }
  }

  fun setPreferredSimSubId(subId: Int) {
    prefs.edit().putInt(KEY_PREFERRED_SIM_SUB_ID, subId).apply()
    _settings.update { it.copy(preferredSimSubId = subId) }
  }

  fun setDefaultSmsPromptDismissed(dismissed: Boolean) {
    prefs.edit().putBoolean(KEY_DEFAULT_SMS_DISMISSED, dismissed).apply()
    _settings.update { it.copy(defaultSmsPromptDismissed = dismissed) }
  }

  fun setEnterKeySendsMessage(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_ENTER_SENDS, enabled).apply()
    _settings.update { it.copy(enterKeySendsMessage = enabled) }
  }

  companion object {
    private const val KEY_THEME = "theme_preference"
    private const val KEY_DELIVERY_REPORTS = "delivery_reports"
    private const val KEY_SHOW_CHAR_COUNT = "show_char_count"
    private const val KEY_OTP_DETECTION = "otp_detection"
    private const val KEY_AUTO_UNARCHIVE = "auto_unarchive"
    private const val KEY_BLOCK_UNKNOWN = "block_unknown"
    private const val KEY_PREFERRED_SIM_SUB_ID = "preferred_sim_sub_id"
    private const val KEY_DEFAULT_SMS_DISMISSED = "default_sms_dismissed"
    private const val KEY_ENTER_SENDS = "enter_sends"
  }
}
