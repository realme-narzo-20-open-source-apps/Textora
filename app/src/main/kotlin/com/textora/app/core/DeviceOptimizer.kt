package com.textora.app.core

import android.app.ActivityManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.provider.Telephony
import android.util.DisplayMetrics
import android.view.WindowManager

data class DeviceProfile(
  val deviceModel: String,
  val manufacturer: String,
  val androidVersion: String,
  val displayLabel: String,
  val totalRamMb: Long,
  val availableRamMb: Long,
  val screenWidthPx: Int,
  val screenHeightPx: Int,
  val isLowOrMidRamProfile: Boolean,
  val coilMemoryCachePercent: Double,
  val coilDiskCacheMb: Long,
  val avatarMaxPx: Int,
  val attachmentMaxPx: Int,
  val useRgb565Images: Boolean,
  val messagePageLimit: Int,
  val isBatteryOptimizationExempt: Boolean,
  val isDefaultSmsApp: Boolean,
)

object DeviceOptimizer {

  fun inspect(context: Context): DeviceProfile {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val totalRamMb = if (memInfo.totalMem > 0L) memInfo.totalMem / (1024L * 1024L) else 4096L
    val availRamMb = if (memInfo.availMem > 0L) memInfo.availMem / (1024L * 1024L) else 1024L

    val (rawWidth, rawHeight) = physicalScreenSize(context)
    val widthPx = minOf(rawWidth, rawHeight)
    val heightPx = maxOf(rawWidth, rawHeight)

    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val isExempt = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false

    return buildDeviceProfile(
      model = Build.MODEL.orEmpty(),
      manufacturer = Build.MANUFACTURER.orEmpty(),
      hardware = Build.HARDWARE.orEmpty(),
      androidRelease = Build.VERSION.RELEASE.orEmpty(),
      sdkInt = Build.VERSION.SDK_INT,
      totalRamMb = totalRamMb,
      availableRamMb = availRamMb,
      screenWidthPx = widthPx,
      screenHeightPx = heightPx,
      isLowRamFlag = am?.isLowRamDevice ?: false,
      isBatteryOptimizationExempt = isExempt,
      isDefaultSmsApp = isDefaultSmsApp(context),
    )
  }

  /** Full panel size; resources.displayMetrics leaves out the navigation bar on 720x1600 panels. */
  private fun physicalScreenSize(context: Context): Pair<Int, Int> {
    val real = runCatching {
      val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
      when {
        wm == null -> null
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
          wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
        else -> DisplayMetrics().also {
          @Suppress("DEPRECATION")
          wm.defaultDisplay.getRealMetrics(it)
        }.let { it.widthPixels to it.heightPixels }
      }
    }.getOrNull()
    if (real != null && real.first > 0 && real.second > 0) return real
    val metrics = context.resources.displayMetrics
    return metrics.widthPixels to metrics.heightPixels
  }

  fun buildDeviceProfile(
    model: String,
    manufacturer: String,
    hardware: String,
    androidRelease: String,
    sdkInt: Int,
    totalRamMb: Long,
    availableRamMb: Long,
    screenWidthPx: Int,
    screenHeightPx: Int,
    isLowRamFlag: Boolean,
    isBatteryOptimizationExempt: Boolean,
    isDefaultSmsApp: Boolean,
  ): DeviceProfile {
    val isNarzo20 = model.equals("RMX2193", ignoreCase = true) ||
      hardware.contains("mt6768", ignoreCase = true) ||
      hardware.contains("mt6769", ignoreCase = true)
    val isLowOrMidRam = isLowRamFlag || totalRamMb <= 4608L || isNarzo20

    val displayLabel = when {
      model.equals("RMX2193", ignoreCase = true) -> "Realme Narzo 20 (RMX2193 · Helio G85)"
      model.isNotBlank() && manufacturer.isNotBlank() -> "$manufacturer $model"
      model.isNotBlank() -> model
      else -> "Android Device"
    }

    val androidVersion = if (androidRelease.isNotBlank()) {
      "Android $androidRelease (API $sdkInt)"
    } else {
      "API $sdkInt"
    }

    return DeviceProfile(
      deviceModel = model,
      manufacturer = manufacturer,
      androidVersion = androidVersion,
      displayLabel = displayLabel,
      totalRamMb = totalRamMb,
      availableRamMb = availableRamMb,
      screenWidthPx = screenWidthPx,
      screenHeightPx = screenHeightPx,
      isLowOrMidRamProfile = isLowOrMidRam,
      coilMemoryCachePercent = if (isLowOrMidRam) 0.10 else 0.16,
      coilDiskCacheMb = if (isLowOrMidRam) 24L else 48L,
      avatarMaxPx = if (isLowOrMidRam) 192 else 256,
      attachmentMaxPx = if (isLowOrMidRam) 720 else 1280,
      useRgb565Images = isLowOrMidRam,
      messagePageLimit = if (isLowOrMidRam) 250 else 500,
      isBatteryOptimizationExempt = isBatteryOptimizationExempt,
      isDefaultSmsApp = isDefaultSmsApp,
    )
  }

  fun isDefaultSmsApp(context: Context): Boolean {
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val rm = context.getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS)) {
          return@runCatching rm.isRoleHeld(RoleManager.ROLE_SMS)
        }
      }
      Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
    }.getOrDefault(false)
  }

  fun buildDefaultSmsIntent(context: Context): Intent? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val rm = context.getSystemService(RoleManager::class.java)
      if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS) && !rm.isRoleHeld(RoleManager.ROLE_SMS)) {
        return rm.createRequestRoleIntent(RoleManager.ROLE_SMS)
      }
    }
    return Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
      putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
    }
  }

  fun openBatteryOptimizationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
      data = Uri.fromParts("package", context.packageName, null)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
      .onFailure { runCatching { context.startActivity(fallback) } }
  }
}
