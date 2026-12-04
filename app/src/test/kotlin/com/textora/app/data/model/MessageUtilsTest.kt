package com.textora.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageUtilsTest {

  @Test
  fun addressNormalizationAndMatching_handleIndianPhoneAndSenderIds() {
    assertTrue(MessageUtils.addressesMatch("+91 98765-43210", "09876543210"))
    assertTrue(MessageUtils.addressesMatch("9876543210", "+919876543210"))
    assertFalse(MessageUtils.addressesMatch("VM-HDFCBK", "AD-HDFCBK"))
    assertTrue(MessageUtils.addressesMatch("vm-hdfcbk", "VM-HDFCBK"))

    assertEquals("+91 98765 43210", MessageUtils.formatDisplayAddress("+919876543210"))
    assertEquals("98765 43210", MessageUtils.formatDisplayAddress("9876543210"))
    assertEquals("VM-HDFCBK", MessageUtils.formatDisplayAddress("VM-HDFCBK"))

    assertTrue(MessageUtils.isSendableAddress("+919876543210"))
    assertTrue(MessageUtils.isSendableAddress("56161"))
    assertFalse(MessageUtils.isSendableAddress("VM-HDFCBK"))
  }

  @Test
  fun calculateSmsSegments_handlesGsmExtendedAndUnicode() {
    val empty = MessageUtils.calculateSmsSegments("")
    assertEquals(1, empty.segmentCount)
    assertEquals(160, empty.remainingInSegment)
    assertFalse(empty.isUnicode)

    val singleGsm = MessageUtils.calculateSmsSegments("Hello Narzo 20!")
    assertEquals(15, singleGsm.length)
    assertEquals(1, singleGsm.segmentCount)
    assertEquals(145, singleGsm.remainingInSegment)
    assertFalse(singleGsm.isUnicode)

    // € is a 2-septet GSM extension character
    val euro = MessageUtils.calculateSmsSegments("€100")
    assertEquals(5, euro.length)
    assertEquals(1, euro.segmentCount)
    assertFalse(euro.isUnicode)

    val longGsm = MessageUtils.calculateSmsSegments("a".repeat(161))
    assertEquals(2, longGsm.segmentCount)
    assertEquals(145, longGsm.remainingInSegment)
    assertFalse(longGsm.isUnicode)

    val unicodeSingle = MessageUtils.calculateSmsSegments("Hi 😊")
    assertEquals(1, unicodeSingle.segmentCount)
    assertTrue(unicodeSingle.isUnicode)
    assertEquals(65, unicodeSingle.remainingInSegment)

    val unicodeMulti = MessageUtils.calculateSmsSegments("😊".repeat(36)) // 72 UTF-16 code units
    assertEquals(2, unicodeMulti.segmentCount)
    assertTrue(unicodeMulti.isUnicode)
  }

  @Test
  fun otpExtractor_extractsRealCodesAndIgnoresAmountsOrDates() {
    assertEquals(
      "482910",
      OtpExtractor.extractOtp("Your OTP for HDFC Bank txn of Rs. 1,499.00 is 482910. Valid for 10 mins."),
    )
    assertEquals(
      "123456",
      OtpExtractor.extractOtp("123456 is your Amazon verification code."),
    )
    assertEquals(
      "847291",
      OtpExtractor.extractOtp("Use verification code 847-291 to sign in."),
    )
    assertEquals(
      "492817",
      OtpExtractor.extractOtp("G-492817 is your Google verification code."),
    )
    assertEquals(
      "9042",
      OtpExtractor.extractOtp("Your 4-digit OTP is 9042."),
    )
    assertNull(
      OtpExtractor.extractOtp("Your A/C XX4321 is debited by INR 5000.00 on 04-12-2026."),
    )
    assertNull(
      OtpExtractor.extractOtp("Hey, call me around 5300 after reaching home."),
    )
  }

  @Test
  fun messageClassifier_categorizesAccurately() {
    assertEquals(
      MessageCategory.OTP,
      MessageClassifier.classify("VM-HDFCBK", "482910 is your OTP for login."),
    )
    assertEquals(
      MessageCategory.TRANSACTIONS,
      MessageClassifier.classify("AD-SBIINB", "Your A/C XX1234 is debited by Rs. 750.00 via UPI."),
    )
    assertEquals(
      MessageCategory.PROMOTIONS,
      MessageClassifier.classify("VM-SHOPBG", "Flat 50% discount on electronics! Shop now."),
    )
    assertEquals(
      MessageCategory.PERSONAL,
      MessageClassifier.classify("+919876543210", "Hey, are we meeting at 6 PM?"),
    )
  }
}
