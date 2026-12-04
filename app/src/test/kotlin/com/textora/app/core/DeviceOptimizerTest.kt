package com.textora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceOptimizerTest {

  @Test
  fun buildDeviceProfile_recognizesRealmeNarzo20AndAppliesLowRamBounds() {
    val profile = DeviceOptimizer.buildDeviceProfile(
      model = "RMX2193",
      manufacturer = "realme",
      hardware = "mt6768",
      androidRelease = "11",
      sdkInt = 30,
      totalRamMb = 3776L,
      availableRamMb = 1400L,
      screenWidthPx = 720,
      screenHeightPx = 1600,
      isLowRamFlag = false,
      isBatteryOptimizationExempt = false,
      isDefaultSmsApp = false,
    )

    assertTrue(profile.displayLabel.contains("Realme Narzo 20"))
    assertTrue(profile.isLowOrMidRamProfile)
    assertEquals(0.10, profile.coilMemoryCachePercent, 0.001)
    assertEquals(24L, profile.coilDiskCacheMb)
    assertEquals(192, profile.avatarMaxPx)
    assertEquals(720, profile.attachmentMaxPx)
    assertEquals(250, profile.messagePageLimit)
    assertTrue(profile.useRgb565Images)
    assertFalse(profile.isBatteryOptimizationExempt)
  }

  @Test
  fun buildDeviceProfile_scalesUpForHighRamDevice() {
    val profile = DeviceOptimizer.buildDeviceProfile(
      model = "Pixel 9",
      manufacturer = "Google",
      hardware = "caiman",
      androidRelease = "15",
      sdkInt = 35,
      totalRamMb = 12288L,
      availableRamMb = 7000L,
      screenWidthPx = 1080,
      screenHeightPx = 2424,
      isLowRamFlag = false,
      isBatteryOptimizationExempt = true,
      isDefaultSmsApp = true,
    )

    assertFalse(profile.isLowOrMidRamProfile)
    assertEquals(0.16, profile.coilMemoryCachePercent, 0.001)
    assertEquals(48L, profile.coilDiskCacheMb)
    assertEquals(256, profile.avatarMaxPx)
    assertEquals(1280, profile.attachmentMaxPx)
    assertEquals(500, profile.messagePageLimit)
    assertFalse(profile.useRgb565Images)
    assertTrue(profile.isDefaultSmsApp)
  }
}
