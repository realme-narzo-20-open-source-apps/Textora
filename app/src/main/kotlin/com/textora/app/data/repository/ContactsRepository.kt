package com.textora.app.data.repository

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.textora.app.data.model.ContactSummary
import com.textora.app.data.model.LabeledNumber
import com.textora.app.data.model.MessageUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ContactsRepository(
  private val context: Context,
  private val scope: CoroutineScope,
) {
  private val _contacts = MutableStateFlow<List<ContactSummary>>(emptyList())
  val contacts: StateFlow<List<ContactSummary>> = _contacts.asStateFlow()

  private val _hasReadPermission = MutableStateFlow(checkReadPermission())
  val hasReadPermission: StateFlow<Boolean> = _hasReadPermission.asStateFlow()

  private val _hasLoadedOnce = MutableStateFlow(false)
  val hasLoadedOnce: StateFlow<Boolean> = _hasLoadedOnce.asStateFlow()

  private var observerRegistered = false
  private var refreshJob: Job? = null

  private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
    override fun onChange(selfChange: Boolean) {
      scheduleRefresh()
    }
  }

  fun checkReadPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
      PackageManager.PERMISSION_GRANTED

  fun checkWritePermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) ==
      PackageManager.PERMISSION_GRANTED

  fun onPermissionsUpdated() {
    val granted = checkReadPermission()
    _hasReadPermission.value = granted
    if (granted) {
      registerObserverIfNeeded()
      refresh()
    } else {
      _contacts.value = emptyList()
    }
  }

  private fun registerObserverIfNeeded() {
    if (observerRegistered || !checkReadPermission()) return
    runCatching {
      context.contentResolver.registerContentObserver(
        ContactsContract.Contacts.CONTENT_URI,
        true,
        contentObserver,
      )
      observerRegistered = true
    }
  }

  private fun scheduleRefresh() {
    refreshJob?.cancel()
    refreshJob = scope.launch {
      delay(250L)
      refreshNow()
    }
  }

  /** Reloads contacts; returns the running job, or null when contacts access is missing. */
  fun refresh(): Job? {
    val granted = checkReadPermission()
    _hasReadPermission.value = granted
    if (!granted) {
      _contacts.value = emptyList()
      return null
    }
    registerObserverIfNeeded()
    return scope.launch {
      refreshNow()
    }
  }

  private suspend fun refreshNow() {
    val loaded = withContext(Dispatchers.IO) { queryAllContacts() }
    _contacts.value = loaded
    _hasLoadedOnce.value = true
  }

  fun findContactByAddress(rawAddress: String): ContactSummary? {
    val key = MessageUtils.matchingKey(rawAddress)
    if (key.isEmpty()) return null
    return _contacts.value.firstOrNull { contact ->
      contact.numbers.any { MessageUtils.matchingKey(it.number) == key }
    }
  }

  fun contactsByMatchingKey(): Map<String, ContactSummary> {
    val map = HashMap<String, ContactSummary>(_contacts.value.size * 2)
    for (contact in _contacts.value) {
      for (num in contact.numbers) {
        val key = MessageUtils.matchingKey(num.number)
        if (key.isNotEmpty() && !map.containsKey(key)) {
          map[key] = contact
        }
      }
    }
    return map
  }

  suspend fun createContact(
    displayName: String,
    phoneNumber: String,
    phoneType: Int = ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
  ): Result<Long> = withContext(Dispatchers.IO) {
    if (!checkWritePermission()) {
      return@withContext Result.failure(SecurityException("Contacts write permission required"))
    }
    val cleanName = displayName.trim()
    val cleanNumber = phoneNumber.trim()
    if (cleanName.isEmpty() || cleanNumber.isEmpty()) {
      return@withContext Result.failure(IllegalArgumentException("Name and phone number are required"))
    }
    runCatching {
      val ops = ArrayList<ContentProviderOperation>(3)
      ops.add(
        ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
          .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
          .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
          .build(),
      )
      ops.add(
        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
          .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
          .withValue(
            ContactsContract.Data.MIMETYPE,
            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
          )
          .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, cleanName)
          .build(),
      )
      ops.add(
        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
          .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
          .withValue(
            ContactsContract.Data.MIMETYPE,
            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
          )
          .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, cleanNumber)
          .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, phoneType)
          .build(),
      )
      val results = context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
      val rawUri = results.firstOrNull()?.uri
      val rawId = rawUri?.let { ContentUris.parseId(it) } ?: -1L
      refreshNow()
      rawId
    }
  }

  private fun queryAllContacts(): List<ContactSummary> {
    if (!checkReadPermission()) return emptyList()
    val projection = arrayOf(
      ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
      ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
      ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
      ContactsContract.CommonDataKinds.Phone.NUMBER,
      ContactsContract.CommonDataKinds.Phone.TYPE,
      ContactsContract.CommonDataKinds.Phone.LABEL,
      ContactsContract.CommonDataKinds.Phone.IS_PRIMARY,
      ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
      ContactsContract.CommonDataKinds.Phone.STARRED,
    )

    class Builder(
      val id: Long,
      val lookupKey: String,
      val displayName: String,
      val photoUri: String?,
      val isStarred: Boolean,
    ) {
      val numbers = mutableListOf<LabeledNumber>()
      val seenKeys = HashSet<String>()
    }

    val grouped = LinkedHashMap<Long, Builder>()
    runCatching {
      context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        projection,
        null,
        null,
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC",
      )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
        val keyCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
        val nameCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
        val numCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val typeCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
        val labelCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)
        val primaryCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.IS_PRIMARY)
        val photoCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
        val starredCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)

        while (cursor.moveToNext()) {
          val rawNum = cursor.getString(numCol).orEmpty().trim()
          if (rawNum.isEmpty()) continue
          val contactId = cursor.getLong(idCol)
          val lookupKey = cursor.getString(keyCol).orEmpty()
          val name = cursor.getString(nameCol).orEmpty().ifBlank { rawNum }
          val phoneType = cursor.getInt(typeCol)
          val customLabel = cursor.getString(labelCol)
          val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
            context.resources,
            phoneType,
            customLabel,
          ).toString()
          val isPrimary = cursor.getInt(primaryCol) != 0
          val photoUri = cursor.getString(photoCol)
          val starred = cursor.getInt(starredCol) != 0

          val builder = grouped.getOrPut(contactId) {
            Builder(
              id = contactId,
              lookupKey = lookupKey,
              displayName = name,
              photoUri = photoUri,
              isStarred = starred,
            )
          }
          val norm = MessageUtils.normalizeAddress(rawNum)
          val dedupKey = MessageUtils.matchingKey(rawNum).ifEmpty { norm }
          if (builder.seenKeys.add(dedupKey)) {
            builder.numbers += LabeledNumber(
              number = rawNum,
              normalizedNumber = norm,
              label = label,
              isPrimary = isPrimary,
            )
          }
        }
      }
    }

    return grouped.values.map { b ->
      val primary = b.numbers.firstOrNull { it.isPrimary } ?: b.numbers.first()
      ContactSummary(
        id = b.id,
        lookupKey = b.lookupKey,
        displayName = b.displayName,
        primaryNumber = primary.number,
        normalizedNumber = primary.normalizedNumber,
        numbers = b.numbers,
        photoUri = b.photoUri,
        isStarred = b.isStarred,
      )
    }
  }
}
