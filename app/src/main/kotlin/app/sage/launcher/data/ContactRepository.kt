package app.sage.launcher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads phone numbers only after READ_CONTACTS has been granted explicitly.
 * There is no account sync, no upload and no contact permission on first run.
 */
class ContactRepository(private val context: Context) {

  fun hasPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
      PackageManager.PERMISSION_GRANTED

  suspend fun loadContacts(): List<LauncherContact> = withContext(Dispatchers.IO) {
    if (!hasPermission()) return@withContext emptyList()
    val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
    val projection = arrayOf(
      ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
      ContactsContract.Contacts.DISPLAY_NAME,
      ContactsContract.CommonDataKinds.Phone.NUMBER,
    )
    val contacts = ArrayList<LauncherContact>()
    val seen = HashSet<Long>()
    runCatching {
      context.contentResolver.query(
        uri,
        projection,
        null,
        null,
        ContactsContract.Contacts.DISPLAY_NAME + " COLLATE NOCASE ASC",
      )?.use { cursor ->
        val idIndex = cursor.getColumnIndexOrThrow(
          ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
        )
        val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME)
        val numberIndex = cursor.getColumnIndexOrThrow(
          ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        while (cursor.moveToNext() && contacts.size < MAX_CONTACTS) {
          val contactId = cursor.getLong(idIndex)
          if (contactId <= 0L || !seen.add(contactId)) continue
          val name = cursor.getString(nameIndex)?.trim().orEmpty()
          val number = cursor.getString(numberIndex)?.trim().orEmpty()
          if (name.isEmpty() || number.isEmpty()) continue
          val searchKey = SearchText.latin(name)
          contacts += LauncherContact(
            contactId = contactId,
            label = name,
            phoneNumber = number,
            searchKey = searchKey,
            initials = SearchText.initialsOf(searchKey),
          )
        }
      }
    }
    contacts
  }

  private companion object {
    const val MAX_CONTACTS = 800
  }
}
