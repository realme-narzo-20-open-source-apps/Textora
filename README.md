# Textora

A fast, privacy-focused Android SMS and MMS messaging app built with Kotlin, Jetpack Compose Material 3, Room, Coil, and Android Telephony — tuned specifically for **Realme Narzo 20 (`RMX2193`, MediaTek Helio G85, 4 GB RAM, 720×1600 HD+)**.

## Features
- **Complete Default Messages Experience**:
  - Full `SMS_DELIVER`, `WAP_PUSH_DELIVER`, `SEND` / `SENDTO`, and `RESPOND_VIA_MESSAGE` support for acting as the device's default SMS and MMS app.
  - Rich `MessagingStyle` notifications with inline Direct Reply, Mark as Read, and one-tap verification code copy.
- **Smart Inbox & Verification Code Extraction**:
  - Automatic on-device categorization (`Personal`, `OTP`, `Transactions`, `Promotions`), pin-to-top threads, mute notifications, drafts, and archive management.
  - Extracts 4–8 digit verification codes while filtering out currency amounts, account numbers, and dates for one-tap copying.
- **Dual-SIM, Scheduled Messages & Quick Templates**:
  - Per-conversation and global SIM selection (`SubscriptionManager` / `SmsManager`), live GSM-7 & UCS-2 character/segment counter, delivery report tracking, scheduled SMS delivery, starred messages, and customizable quick reply templates.
- **On-Device Sender Blocking & Search**:
  - Local blocklist supporting both phone numbers and alphanumeric sender IDs, optional unknown-sender filtering, blocked attempt log, and full-text message search with persisted history.
- **Realme Narzo 20 Optimizations (`DeviceOptimizer`)**:
  - Constrains Coil avatar decoding to `192px` and MMS images to `720px` in `RGB_565` with a compact `10%` heap memory cache, `24 MB` disk cache, and bounded message paging (`250` per load) for 4 GB RAM stability.
  - Includes a Device Hardware Optimization card and direct Battery Optimization settings shortcut in Settings for reliable background message delivery on Realme UI.

## Building & Testing
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug & minified release APKs
./gradlew assembleDebug
./gradlew assembleRelease

# Run instrumented E2E tests on a connected Android device
./gradlew connectedDebugAndroidTest
```

## License
Licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). See [LICENSE](LICENSE).
