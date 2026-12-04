package com.textora.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.textora.app.data.model.ThemePreference
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TextoraEndToEndUiTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @After
  fun restoreCleanState() {
    val app = composeRule.activity.application as TextoraApp
    app.container.settingsStore.setThemePreference(ThemePreference.DARK)
    app.container.settingsStore.setShowCharacterCount(true)
    app.container.settingsStore.setOtpDetectionEnabled(true)
    app.container.settingsStore.setBlockUnknownSenders(false)
    runBlocking {
      app.container.blockedRepository.unblockSender("TX-SPAM99")
      app.container.database.searchHistoryDao().clearAll()
      val pending = app.container.database.scheduledMessageDao().getPending()
      pending.filter { it.address == "9876543210" }.forEach {
        app.container.scheduledMessageManager.delete(it.id)
      }
    }
  }

  @Test
  fun tabsSearchSettingsAndThemeToggle_workEndToEnd() {
    composeRule.onNodeWithText("Textora").assertIsDisplayed()

    // Inbox filter chips
    composeRule.onNodeWithTag("inbox_filter_unread").performClick()
    composeRule.onNodeWithTag("inbox_filter_otp").performClick()
    composeRule.onNodeWithTag("inbox_filter_all").performClick()

    // Saved tab (Starred & Scheduled)
    composeRule.onNodeWithTag("tab_starred").performClick()
    composeRule.onNodeWithTag("starred_title").assertIsDisplayed()
    composeRule.onNodeWithTag("saved_filter_scheduled").performClick()
    composeRule.onNodeWithTag("saved_filter_starred").performClick()

    // Contacts tab
    composeRule.onNodeWithTag("tab_contacts").performClick()
    composeRule.onNodeWithTag("contacts_title").assertIsDisplayed()

    // Archive tab (Archived & Blocked)
    composeRule.onNodeWithTag("tab_archive").performClick()
    composeRule.onNodeWithTag("archive_title").assertIsDisplayed()
    composeRule.onNodeWithTag("archive_filter_blocked").performClick()
    composeRule.onNodeWithTag("archive_filter_archived").performClick()

    // Inbox -> Search
    composeRule.onNodeWithTag("tab_inbox").performClick()
    composeRule.onNodeWithTag("inbox_search_btn").performClick()
    composeRule.onNodeWithTag("search_input").assertIsDisplayed()
    composeRule.onNodeWithTag("search_input").performTextInput("9876543210")
    composeRule.onNodeWithTag("search_input").performImeAction()
    composeRule.onNodeWithText("Message 98765 43210", substring = true).assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Back").performClick()

    // Inbox -> Settings
    composeRule.onNodeWithTag("inbox_settings_btn").performClick()
    composeRule.onNodeWithText("Device Hardware Optimization").assertIsDisplayed()
    composeRule.onNodeWithText("RGB_565", substring = true).assertIsDisplayed()

    val app = composeRule.activity.application as TextoraApp
    assertTrue(app.container.settingsStore.settings.value.showCharacterCount)
    composeRule.onNodeWithTag("switch_char_count").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertFalse(app.container.settingsStore.settings.value.showCharacterCount)
    composeRule.onNodeWithTag("switch_char_count").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertTrue(app.container.settingsStore.settings.value.showCharacterCount)

    // Light -> Dark theme switching
    composeRule.onNodeWithTag("theme_light").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals(ThemePreference.LIGHT, app.container.settingsStore.settings.value.themePreference)
    composeRule.onNodeWithTag("theme_dark").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals(ThemePreference.DARK, app.container.settingsStore.settings.value.themePreference)
  }

  @Test
  fun composeScheduleAndBlockedSenders_workEndToEnd() {
    // Open New Message -> type recipient -> open Conversation -> compose & schedule
    composeRule.onNodeWithTag("inbox_compose_fab").performClick()
    composeRule.onNodeWithTag("new_message_title").assertIsDisplayed()
    composeRule.onNodeWithTag("new_message_recipient_input").performTextInput("9876543210")
    composeRule.onNodeWithTag("new_message_direct_chip").performClick()

    composeRule.onNodeWithTag("conversation_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("composer_input").performTextInput("Hello Narzo 20!")
    composeRule.onNodeWithTag("composer_char_count").assertIsDisplayed()
    composeRule.onNodeWithText("145", substring = true).assertIsDisplayed()

    // Schedule this message for later (does not transmit any real SMS)
    composeRule.onNodeWithTag("composer_schedule_btn").performClick()
    composeRule.onNodeWithText("In 1 hour").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000L) {
      composeRule.onAllNodesWithText("Scheduled", substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithContentDescription("Back").performClick()

    // Verify scheduled message appears under Saved -> Scheduled tab, then remove it
    composeRule.onNodeWithTag("tab_starred").performClick()
    composeRule.onNodeWithTag("saved_filter_scheduled").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000L) {
      composeRule.onAllNodesWithText("Hello Narzo 20!").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithContentDescription("Delete scheduled").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000L) {
      composeRule.onAllNodesWithText("Hello Narzo 20!").fetchSemanticsNodes().isEmpty()
    }

    // Open Blocked Senders via Settings -> block and unblock TX-SPAM99
    composeRule.onNodeWithTag("tab_inbox").performClick()
    composeRule.onNodeWithTag("inbox_settings_btn").performClick()
    composeRule.onNodeWithTag("setting_blocked_senders").performScrollTo().performClick()
    composeRule.onNodeWithTag("blocked_title").assertIsDisplayed()

    composeRule.onNodeWithTag("blocked_add_btn").performClick()
    composeRule.onNodeWithTag("block_dialog_address").performTextInput("TX-SPAM99")
    composeRule.onNodeWithTag("block_dialog_label").performTextInput("Promo")
    composeRule.onNodeWithTag("block_dialog_confirm").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000L) {
      composeRule.onAllNodesWithText("TX-SPAM99").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("unblock_TX-SPAM99").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000L) {
      composeRule.onAllNodesWithText("TX-SPAM99").fetchSemanticsNodes().isEmpty()
    }
    composeRule.onNodeWithContentDescription("Back").performClick()
  }
}
