package com.vela.assistant.data.tool

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.vela.assistant.R
import com.vela.assistant.data.local.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContactsTools @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lang: AppLanguage,
) {
    fun lookupContact(name: String): String {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return lang.text(R.string.perm_contacts)
        }
        // Matched in Kotlin, not SQL LIKE: SQLite ignores case only for ASCII and never ignores
        // accents, so a transcribed "jose" would miss "José".
        val contacts = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                contacts += (c.getString(0) ?: continue) to (c.getString(1) ?: continue)
            }
        }
        val (id, displayName) = bestMatch(contacts, name) { it.second }
            ?: return lang.text(R.string.tool_contact_none, name)
        val phones = phonesFor(id)
        return if (phones.isEmpty()) lang.text(R.string.tool_contact_no_number, displayName)
        else lang.text(R.string.tool_contact, displayName, phones.joinToString(", "))
    }

    private fun phonesFor(contactId: String): List<String> {
        val phones = mutableListOf<String>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId),
            null,
        )?.use { c ->
            while (c.moveToNext()) c.getString(0)?.let { phones += it }
        }
        return phones.distinct()
    }
}
