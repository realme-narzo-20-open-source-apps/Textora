package com.textora.app.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.textora.app.data.model.SimAccountInfo

class SimRepository(private val context: Context) {

  fun hasPhoneStatePermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
      PackageManager.PERMISSION_GRANTED

  fun getActiveSims(): List<SimAccountInfo> {
    if (!hasPhoneStatePermission()) return emptyList()
    val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
      ?: return emptyList()
    return runCatching {
      val list = sm.activeSubscriptionInfoList.orEmpty()
      list.sortedBy { it.simSlotIndex }.mapIndexed { idx, info ->
        val slot = if (info.simSlotIndex >= 0) info.simSlotIndex else idx
        val carrier = info.carrierName?.toString()?.takeIf { it.isNotBlank() }
          ?: info.displayName?.toString()?.takeIf { it.isNotBlank() }
          ?: "SIM ${slot + 1}"
        @Suppress("DEPRECATION")
        val number = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          runCatching { sm.getPhoneNumber(info.subscriptionId) }.getOrDefault("")
        } else {
          info.number.orEmpty()
        }
        SimAccountInfo(
          subscriptionId = info.subscriptionId,
          slotIndex = slot,
          label = "SIM ${slot + 1}",
          carrierName = carrier,
          number = number,
        )
      }
    }.getOrDefault(emptyList())
  }

  fun simLabelForSubId(subId: Int, sims: List<SimAccountInfo> = getActiveSims()): String {
    if (subId < 0 || sims.size <= 1) return ""
    return sims.firstOrNull { it.subscriptionId == subId }?.label.orEmpty()
  }

  fun resolveSmsManager(subId: Int): SmsManager {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val base = context.getSystemService(SmsManager::class.java)
      if (subId >= 0 && base != null) {
        runCatching { base.createForSubscriptionId(subId) }.getOrElse { base }
      } else {
        @Suppress("DEPRECATION")
        base ?: SmsManager.getDefault()
      }
    } else {
      @Suppress("DEPRECATION")
      if (subId >= 0) {
        runCatching { SmsManager.getSmsManagerForSubscriptionId(subId) }
          .getOrElse { SmsManager.getDefault() }
      } else {
        SmsManager.getDefault()
      }
    }
  }
}
