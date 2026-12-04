package com.textora.app.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ThemePreference {
  SYSTEM,
  DARK,
  LIGHT,
}

enum class InboxFilter(val label: String) {
  ALL("All"),
  UNREAD("Unread"),
  PERSONAL("Personal"),
  OTP("OTP"),
  TRANSACTIONS("Transactions"),
}

enum class MessageCategory(val label: String) {
  PERSONAL("Personal"),
  OTP("OTP"),
  TRANSACTIONS("Transactions"),
  PROMOTIONS("Promotions"),
}

enum class ContactsFilter(val label: String) {
  ALL("All"),
  FAVORITES("Favorites"),
}

enum class MessageStatus {
  RECEIVED,
  SENDING,
  SENT,
  DELIVERED,
  FAILED,
}

enum class MessageDirection {
  INCOMING,
  OUTGOING,
}

data class SimAccountInfo(
  val subscriptionId: Int,
  val slotIndex: Int,
  val label: String,
  val carrierName: String,
  val number: String,
)

data class LabeledNumber(
  val number: String,
  val normalizedNumber: String,
  val label: String,
  val isPrimary: Boolean = false,
)

data class ContactSummary(
  val id: Long,
  val lookupKey: String,
  val displayName: String,
  val primaryNumber: String,
  val normalizedNumber: String,
  val numbers: List<LabeledNumber>,
  val photoUri: String? = null,
  val isStarred: Boolean = false,
)

data class SmsAttachment(
  val id: Long,
  val contentUri: String,
  val mimeType: String,
  val fileName: String = "",
)

data class ChatMessage(
  val messageKey: String,
  val providerId: Long,
  val threadId: Long,
  val address: String,
  val body: String,
  val timestampMs: Long,
  val direction: MessageDirection,
  val status: MessageStatus,
  val isRead: Boolean,
  val isMms: Boolean = false,
  val subject: String = "",
  val subId: Int = -1,
  val simLabel: String = "",
  val attachments: List<SmsAttachment> = emptyList(),
  val isStarred: Boolean = false,
) {
  val detectedOtp: String?
    get() = if (direction == MessageDirection.INCOMING) OtpExtractor.extractOtp(body) else null
}

data class ConversationSummary(
  val threadId: Long,
  val address: String,
  val normalizedKey: String,
  val displayName: String,
  val photoUri: String? = null,
  val contactId: Long = -1L,
  val snippet: String,
  val timestampMs: Long,
  val unreadCount: Int,
  val messageCount: Int,
  val isPinned: Boolean = false,
  val isArchived: Boolean = false,
  val isMuted: Boolean = false,
  val isBlocked: Boolean = false,
  val category: MessageCategory = MessageCategory.PERSONAL,
  val detectedOtp: String? = null,
  val simLabel: String = "",
  val hasMms: Boolean = false,
  val draftText: String = "",
)

data class MessageSearchHit(
  val messageKey: String,
  val threadId: Long,
  val address: String,
  val displayName: String,
  val body: String,
  val timestampMs: Long,
)

data class SmsSegmentInfo(
  val length: Int,
  val segmentCount: Int,
  val remainingInSegment: Int,
  val isUnicode: Boolean,
)

object MessageUtils {

  private const val GSM_BASIC =
    "@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\u001BÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
  private const val GSM_EXTENDED = "^{}\\[~]|€"

  fun isAlphanumericSender(raw: String): Boolean {
    return raw.any { it.isLetter() }
  }

  fun normalizeAddress(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    if (isAlphanumericSender(trimmed)) {
      return trimmed.uppercase(Locale.US)
    }
    val sb = StringBuilder(trimmed.length)
    trimmed.forEachIndexed { idx, ch ->
      when {
        ch == '+' && idx == 0 -> sb.append(ch)
        ch.isDigit() || ch == '*' || ch == '#' -> sb.append(ch)
      }
    }
    return sb.toString()
  }

  fun digitsOnly(raw: String): String = buildString(raw.length) {
    for (ch in raw) {
      if (ch.isDigit()) append(ch)
    }
  }

  fun matchingKey(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    if (isAlphanumericSender(trimmed)) {
      return trimmed.uppercase(Locale.US)
    }
    val norm = normalizeAddress(trimmed)
    val digits = digitsOnly(norm)
    return if (digits.length >= 10) digits.takeLast(10) else digits
  }

  fun addressesMatch(a: String, b: String): Boolean {
    val keyA = matchingKey(a)
    val keyB = matchingKey(b)
    if (keyA.isEmpty() || keyB.isEmpty()) return false
    return keyA == keyB
  }

  fun isSendableAddress(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return false
    return trimmed.any { it.isDigit() }
  }

  fun formatDisplayAddress(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "Unknown"
    if (isAlphanumericSender(trimmed)) return trimmed
    val norm = normalizeAddress(trimmed)
    if (norm.startsWith("+91") && norm.length == 13) {
      return "+91 ${norm.substring(3, 8)} ${norm.substring(8)}"
    }
    if (norm.startsWith("+1") && norm.length == 12) {
      return "+1 (${norm.substring(2, 5)}) ${norm.substring(5, 8)}-${norm.substring(8)}"
    }
    if (!norm.startsWith("+") && norm.length == 10) {
      return "${norm.substring(0, 5)} ${norm.substring(5)}"
    }
    return trimmed
  }

  fun calculateSmsSegments(text: String): SmsSegmentInfo {
    if (text.isEmpty()) {
      return SmsSegmentInfo(length = 0, segmentCount = 1, remainingInSegment = 160, isUnicode = false)
    }
    var septets = 0
    var isUnicode = false
    for (ch in text) {
      when {
        GSM_BASIC.indexOf(ch) >= 0 -> septets += 1
        GSM_EXTENDED.indexOf(ch) >= 0 -> septets += 2
        else -> {
          isUnicode = true
          break
        }
      }
    }
    return if (!isUnicode) {
      val singleMax = 160
      val multiMax = 153
      if (septets <= singleMax) {
        SmsSegmentInfo(
          length = septets,
          segmentCount = 1,
          remainingInSegment = singleMax - septets,
          isUnicode = false,
        )
      } else {
        val segments = (septets + multiMax - 1) / multiMax
        val remainder = segments * multiMax - septets
        SmsSegmentInfo(
          length = septets,
          segmentCount = segments,
          remainingInSegment = remainder,
          isUnicode = false,
        )
      }
    } else {
      val len = text.length
      val singleMax = 70
      val multiMax = 67
      if (len <= singleMax) {
        SmsSegmentInfo(
          length = len,
          segmentCount = 1,
          remainingInSegment = singleMax - len,
          isUnicode = true,
        )
      } else {
        val segments = (len + multiMax - 1) / multiMax
        val remainder = segments * multiMax - len
        SmsSegmentInfo(
          length = len,
          segmentCount = segments,
          remainingInSegment = remainder,
          isUnicode = true,
        )
      }
    }
  }

  fun formatTimestamp(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs <= 0L) return ""
    val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
    val calThen = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    val sameYear = calNow.get(Calendar.YEAR) == calThen.get(Calendar.YEAR)
    val sameDay = sameYear && calNow.get(Calendar.DAY_OF_YEAR) == calThen.get(Calendar.DAY_OF_YEAR)
    if (sameDay) {
      return timeFmt.format(Date(timestampMs))
    }
    val yesterday = Calendar.getInstance().apply {
      timeInMillis = nowMs
      add(Calendar.DAY_OF_YEAR, -1)
    }
    val isYesterday = yesterday.get(Calendar.YEAR) == calThen.get(Calendar.YEAR) &&
      yesterday.get(Calendar.DAY_OF_YEAR) == calThen.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) {
      return "Yesterday"
    }
    val datePattern = if (sameYear) "MMM d" else "MMM d, yyyy"
    return SimpleDateFormat(datePattern, Locale.getDefault()).format(Date(timestampMs))
  }

  fun formatFullTimestamp(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs <= 0L) return ""
    val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
    val calThen = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    val sameYear = calNow.get(Calendar.YEAR) == calThen.get(Calendar.YEAR)
    val sameDay = sameYear && calNow.get(Calendar.DAY_OF_YEAR) == calThen.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return timeFmt.format(Date(timestampMs))
    val yesterday = Calendar.getInstance().apply {
      timeInMillis = nowMs
      add(Calendar.DAY_OF_YEAR, -1)
    }
    val isYesterday = yesterday.get(Calendar.YEAR) == calThen.get(Calendar.YEAR) &&
      yesterday.get(Calendar.DAY_OF_YEAR) == calThen.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) return "Yesterday · ${timeFmt.format(Date(timestampMs))}"
    val datePattern = if (sameYear) "MMM d · h:mm a" else "MMM d, yyyy · h:mm a"
    return SimpleDateFormat(datePattern, Locale.getDefault()).format(Date(timestampMs))
  }
}

object OtpExtractor {

  private val cueRegex = Regex(
    """\b(otp|one[\s-]?time[\s-]?(?:password|passcode|pin|code)|verification[\s-]?code|security[\s-]?code|auth(?:entication)?[\s-]?code|login[\s-]?code|passcode|verify|verification|2fa|mfa|pin)\b""",
    RegexOption.IGNORE_CASE,
  )

  private val negativeCueRegex = Regex(
    """\b(rs\.?|inr|usd|eur|amt|amount|balance|bal|debited|credited|a/c|acct|account|order\s*id|ref\s*no|utr)\b""",
    RegexOption.IGNORE_CASE,
  )

  // Matches 4-8 digits (or 3-3 hyphenated like 847-291, or G-123456), not preceded by currency/letter/dot/dash
  private val labeledOtpRegex = Regex(
    """(?:otp|code|pin|passcode)\s*(?:is|:|=|-|\s)?\s*(?:[Gg]-)?(\d{3}-\d{3}|\d{4,8})\b""",
    RegexOption.IGNORE_CASE,
  )

  private val leadingOtpRegex = Regex(
    """(?:^|\s)(?:[Gg]-)?(\d{3}-\d{3}|\d{4,8})\s+(?:is\s+your|is\s+the)\s+(?:[a-z0-9\-]+\s+){0,3}(?:otp|code|pin|passcode|verification)\b""",
    RegexOption.IGNORE_CASE,
  )

  private val standaloneDigitsRegex = Regex("""(?<![\d.,/\*Xx#])(?:[Gg]-)?(\d{3}-\d{3}|\d{4,8})(?![\d,]|(?:\.\d))""")

  private val currencyBeforeRegex = Regex("""(?:rs\.?|inr|₹|\$|€)\s*$""", RegexOption.IGNORE_CASE)

  fun extractOtp(body: String): String? {
    if (body.isBlank() || body.length > 600) return null
    if (!cueRegex.containsMatchIn(body)) return null

    leadingOtpRegex.find(body)?.groupValues?.getOrNull(1)?.let { candidate ->
      val clean = candidate.replace("-", "")
      if (isValidOtpLength(clean)) return clean
    }

    labeledOtpRegex.find(body)?.groupValues?.getOrNull(1)?.let { candidate ->
      val clean = candidate.replace("-", "")
      if (isValidOtpLength(clean) && !looksLikeYear(clean, body)) return clean
    }

    val matches = standaloneDigitsRegex.findAll(body).toList()
    for (match in matches) {
      val start = match.range.first
      val prefix = body.substring((start - 10).coerceAtLeast(0), start)
      if (currencyBeforeRegex.containsMatchIn(prefix)) continue
      val rawCandidate = match.groupValues[1]
      val clean = rawCandidate.replace("-", "")
      if (!isValidOtpLength(clean)) continue
      if (looksLikeYear(clean, body)) continue
      if (negativeCueRegex.containsMatchIn(prefix)) continue
      return clean
    }
    return null
  }

  private fun isValidOtpLength(code: String): Boolean = code.length in 4..8

  private fun looksLikeYear(code: String, body: String): Boolean {
    if (code.length != 4) return false
    val num = code.toIntOrNull() ?: return false
    if (num !in 2020..2035) return false
    return body.contains("-$code") || body.contains("/$code")
  }
}

object MessageClassifier {

  private val transactionRegex = Regex(
    """\b(debited|credited|a/c|acct|account|upi|neft|imps|rtgs|txn|transaction|bal|balance|inr|rs\.?|₹|bank|card|bill|invoice|payment|paid|delivered|shipped|dispatched|order|pnr|booking)\b""",
    RegexOption.IGNORE_CASE,
  )

  private val promoRegex = Regex(
    """\b(offer|discount|sale|cashback|coupon|promo|voucher|subscribe|unsubscribe|opt[\s-]?out|shop\s+now|limited\s+time|flat\s+\d+%)\b""",
    RegexOption.IGNORE_CASE,
  )

  fun classify(address: String, body: String): MessageCategory {
    if (OtpExtractor.extractOtp(body) != null) {
      return MessageCategory.OTP
    }
    if (transactionRegex.containsMatchIn(body)) {
      return MessageCategory.TRANSACTIONS
    }
    if (promoRegex.containsMatchIn(body) || MessageUtils.isAlphanumericSender(address)) {
      return MessageCategory.PROMOTIONS
    }
    return MessageCategory.PERSONAL
  }
}
