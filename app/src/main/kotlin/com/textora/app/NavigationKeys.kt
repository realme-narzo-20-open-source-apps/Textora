package com.textora.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object InboxKey : NavKey

@Serializable
data object StarredKey : NavKey

@Serializable
data object ContactsKey : NavKey

@Serializable
data object ArchiveKey : NavKey

@Serializable
data object SearchKey : NavKey

@Serializable
data object SettingsKey : NavKey

@Serializable
data object BlockedSendersKey : NavKey

@Serializable
data class NewConversationKey(
  val prefillAddress: String = "",
  val prefillBody: String = "",
) : NavKey

@Serializable
data class ConversationKey(
  val threadId: Long,
  val address: String,
  val displayName: String,
  val prefillBody: String = "",
) : NavKey
